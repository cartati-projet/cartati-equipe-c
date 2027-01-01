package com.bankati.issuer.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.AuthStatus;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.DeclineCode;
import com.bankati.issuer.domain.LedgerType;
import com.bankati.issuer.domain.PaymentAuthorization;
import com.bankati.issuer.domain.Refund;
import com.bankati.issuer.dto.RefundRequest;
import com.bankati.issuer.dto.RefundResponse;
import com.bankati.issuer.dto.TransactionStatusResponse;
import com.bankati.issuer.exception.Errors;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.repository.OtpChallengeRepository;
import com.bankati.issuer.repository.PaymentAuthorizationRepository;
import com.bankati.issuer.repository.RefundRepository;

/**
 * Après l'autorisation : capture, reversal (annulation), remboursement et libération des provisions expirées.
 *
 * Verrous, toujours dans le même ordre pour éviter les interblocages : d'abord la transaction
 * (payments.lockById), ensuite le compte (accounts.lockById). Chaque opération est rejouable sans effet de plus.
 */
@Service
public class PaymentOperationsService {

    private static final Logger log = LoggerFactory.getLogger(PaymentOperationsService.class);

    private final PaymentAuthorizationRepository payments;
    private final AccountRepository accounts;
    private final CardRepository cards;
    private final RefundRepository refunds;
    private final OtpChallengeRepository otps;
    private final LedgerService ledger;
    private final OtpOutbox outbox;
    private final Clock clock;
    private final TransactionTemplate tx;

    public PaymentOperationsService(PaymentAuthorizationRepository payments, AccountRepository accounts,
                                    CardRepository cards, RefundRepository refunds, OtpChallengeRepository otps,
                                    LedgerService ledger, OtpOutbox outbox, Clock clock,
                                    PlatformTransactionManager transactionManager) {
        this.payments = payments;
        this.accounts = accounts;
        this.cards = cards;
        this.refunds = refunds;
        this.otps = otps;
        this.ledger = ledger;
        this.outbox = outbox;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // ------------------------------------------------------------------ capture

    /** AUTORISEE vers CAPTUREE : la provision devient un débit. Une seule fois, pour le montant autorisé. */
    public TransactionStatusResponse capture(UUID transactionId, long amountCents) {
        return tx.execute(status -> {
            PaymentAuthorization pa = payments.lockById(transactionId).orElseThrow(Errors::transactionNotFound);
            if (pa.getStatus() == AuthStatus.CAPTUREE || pa.getStatus() == AuthStatus.REMBOURSEE) {
                if (pa.getCapturedCents() != amountCents) {
                    throw Errors.idempotencyConflict();
                }
                return TransactionStatusResponse.from(pa); // rejeu : aucun second débit
            }
            if (pa.getStatus() != AuthStatus.AUTORISEE) {
                throw Errors.invalidTransition("Capture impossible depuis le statut " + pa.getStatus());
            }
            if (amountCents != pa.getAmountCents()) {
                throw Errors.validation("Le montant capturé doit être égal au montant autorisé");
            }
            Instant now = clock.instant();
            Account account = accounts.lockById(pa.getAccountId()).orElseThrow();
            account.capture(amountCents);
            ledger.record(account, transactionId, transactionId, LedgerType.CAPTURE, amountCents,
                    -amountCents, -amountCents, now);
            pa.capture(amountCents, now);

            Card card = cards.findById(pa.getCardId()).orElseThrow();
            if (card.isSingleUse()) {
                card.close(); // carte virtuelle à usage unique : consommée
            }
            return TransactionStatusResponse.from(pa);
        });
    }

    // ------------------------------------------------------------------ reversal

    /**
     * Annule une autorisation (reversal) : libère la provision. Idempotent. Une transaction inconnue de
     * l'émetteur (la demande n'est jamais arrivée) est mémorisée comme annulée : si l'autorisation arrive
     * en retard, elle est écartée et ne débite rien.
     */
    public TransactionStatusResponse reverse(UUID transactionId) {
        try {
            return tx.execute(status -> doReverse(transactionId));
        } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
            // Une autorisation du même identifiant vient d'être enregistrée : on recommence, on la trouvera.
            return tx.execute(status -> doReverse(transactionId));
        }
    }

    private TransactionStatusResponse doReverse(UUID transactionId) {
        Instant now = clock.instant();
        Optional<PaymentAuthorization> found = payments.lockById(transactionId);
        if (found.isEmpty()) {
            PaymentAuthorization tombstone = payments.saveAndFlush(
                    PaymentAuthorization.reversedBeforeArrival(transactionId, now));
            return TransactionStatusResponse.from(tombstone);
        }
        PaymentAuthorization pa = found.get();
        switch (pa.getStatus()) {
            case ANNULEE, REFUSEE -> {
                // déjà terminée : rien à défaire
            }
            case EN_ATTENTE -> {
                otps.findById(transactionId).ifPresent(otps::delete);
                afterCommit(() -> outbox.remove(transactionId));
                pa.cancel(now);
            }
            case AUTORISEE -> releaseHold(pa, now);
            default -> throw Errors.invalidTransition("Annulation impossible : la transaction est déjà " + pa.getStatus());
        }
        return TransactionStatusResponse.from(pa);
    }

    private void releaseHold(PaymentAuthorization pa, Instant now) {
        long held = pa.getHeldCents();
        Account account = accounts.lockById(pa.getAccountId()).orElseThrow();
        if (held > 0) {
            account.release(held);
            ledger.record(account, pa.getTransactionId(), pa.getTransactionId(), LedgerType.RELEASE, held, 0, -held, now);
        }
        pa.cancel(now);
    }

    // ------------------------------------------------------------------ remboursement

    /**
     * Rembourse tout ou partie d'une transaction capturée. Le crédit va sur le compte débité à l'origine,
     * même si la carte a expiré depuis (carte virtuelle expirée comprise). Idempotent sur refundId.
     */
    public RefundResponse refund(RefundRequest request) {
        return tx.execute(status -> {
            UUID transactionId = request.transactionId();
            long amount = request.amountCents();
            PaymentAuthorization pa = payments.lockById(transactionId).orElseThrow(Errors::transactionNotFound);

            Optional<Refund> previous = refunds.findById(request.refundId());
            if (previous.isPresent()) {
                Refund r = previous.get();
                if (!r.getTransactionId().equals(transactionId) || r.getAmountCents() != amount) {
                    throw Errors.idempotencyConflict();
                }
                return response(r.getRefundId(), pa); // rejeu : crédité une seule fois
            }
            if (pa.getStatus() != AuthStatus.CAPTUREE && pa.getStatus() != AuthStatus.REMBOURSEE) {
                throw Errors.invalidTransition("Remboursement impossible depuis le statut " + pa.getStatus());
            }
            if (amount > pa.remainingRefundableCents()) {
                throw Errors.refundExceedsCaptured();
            }
            Instant now = clock.instant();
            Account account = accounts.lockById(pa.getAccountId()).orElseThrow();
            account.credit(amount);
            ledger.record(account, transactionId, request.refundId(), LedgerType.REFUND, amount, amount, 0, now);
            refunds.save(new Refund(request.refundId(), transactionId, amount, now));
            pa.refund(amount, now);
            return response(request.refundId(), pa);
        });
    }

    private static RefundResponse response(UUID refundId, PaymentAuthorization pa) {
        return new RefundResponse(refundId, pa.getTransactionId(), AuthStatus.REMBOURSEE, pa.getRefundedCents(),
                pa.remainingRefundableCents(), pa.getUpdatedAt());
    }

    // ------------------------------------------------------------------ tâches planifiées

    /** Libère les provisions non capturées après leur durée de vie et refuse les OTP jamais saisis. */
    public int expireStale() {
        Instant now = clock.instant();
        int processed = 0;
        List<UUID> holds = payments.findByStatusAndExpiresAtBefore(AuthStatus.AUTORISEE, now).stream()
                .map(PaymentAuthorization::getTransactionId).toList();
        for (UUID id : holds) {
            processed += expireHold(id, now) ? 1 : 0;
        }
        for (UUID id : payments.findPendingWithExpiredOtp(AuthStatus.EN_ATTENTE, now)) {
            processed += expireOtp(id, now) ? 1 : 0;
        }
        return processed;
    }

    private boolean expireHold(UUID id, Instant now) {
        try {
            return Boolean.TRUE.equals(tx.execute(status -> {
                PaymentAuthorization pa = payments.lockById(id).orElse(null);
                if (pa == null || pa.getStatus() != AuthStatus.AUTORISEE || pa.getExpiresAt() == null
                        || pa.getExpiresAt().isAfter(now)) {
                    return false; // capturée ou annulée entre-temps
                }
                releaseHold(pa, now);
                log.info("Provision expirée libérée");
                return true;
            }));
        } catch (RuntimeException e) {
            log.warn("Libération impossible, nouvelle tentative au prochain passage : {}", e.getClass().getSimpleName());
            return false;
        }
    }

    private boolean expireOtp(UUID id, Instant now) {
        try {
            return Boolean.TRUE.equals(tx.execute(status -> {
                PaymentAuthorization pa = payments.lockById(id).orElse(null);
                if (pa == null || pa.getStatus() != AuthStatus.EN_ATTENTE) {
                    return false;
                }
                otps.findById(id).ifPresent(otps::delete);
                afterCommit(() -> outbox.remove(id));
                pa.refuse(DeclineCode.OTP_INVALIDE, now);
                return true;
            }));
        } catch (RuntimeException e) {
            log.warn("Expiration OTP impossible : {}", e.getClass().getSimpleName());
            return false;
        }
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
