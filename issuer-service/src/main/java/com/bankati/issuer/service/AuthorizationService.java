package com.bankati.issuer.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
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

import com.bankati.issuer.config.IssuerProperties;
import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.AuthStatus;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardLimit;
import com.bankati.issuer.domain.CardStatus;
import com.bankati.issuer.domain.Channel;
import com.bankati.issuer.domain.DeclineCode;
import com.bankati.issuer.domain.LedgerType;
import com.bankati.issuer.domain.OtpChallenge;
import com.bankati.issuer.domain.PaymentAuthorization;
import com.bankati.issuer.domain.WalletStatus;
import com.bankati.issuer.dto.AuthorizationRequest;
import com.bankati.issuer.dto.AuthorizationResponse;
import com.bankati.issuer.exception.Errors;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.CardLimitRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.repository.OtpChallengeRepository;
import com.bankati.issuer.repository.PaymentAuthorizationRepository;
import com.bankati.issuer.repository.WalletTokenRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Décision d'autorisation : le cœur de l'émetteur.
 *
 * Ordre des vérifications (on s'arrête au premier refus) :
 *   1. idempotence : même transactionId déjà vu, on rejoue la réponse sans rien recalculer ;
 *   2. carte connue, CVV et expiration cohérents ;
 *   3. état de la carte (active, non bloquée, carte mère active pour une virtuelle) ;
 *   4. expiration, comparée à l'instant exact de la demande ;
 *   5. plafonds (par transaction, du jour, du mois) ;
 *   6. OTP, pour un paiement en ligne : la transaction reste EN_ATTENTE ;
 *   7. solde disponible ;
 *   8. réservation (provision) du montant, avec une ligne HOLD dans le journal.
 *
 * Les transactions de base sont ouvertes explicitement avec un TransactionTemplate : il n'y a aucun
 * appel interne à une méthode @Transactional (qui serait sans effet) et on maîtrise le moment où une
 * erreur de concurrence est rattrapée.
 */
@Service
public class AuthorizationService {

    private static final Logger log = LoggerFactory.getLogger(AuthorizationService.class);

    /** Statuts qui comptent dans le cumul des plafonds. */
    private static final Set<AuthStatus> COUNTED = EnumSet.of(AuthStatus.AUTORISEE, AuthStatus.CAPTUREE,
            AuthStatus.REMBOURSEE);

    private final PaymentAuthorizationRepository payments;
    private final CardRepository cards;
    private final CardLimitRepository limits;
    private final AccountRepository accounts;
    private final OtpChallengeRepository otps;
    private final WalletTokenRepository wallets;
    private final LedgerService ledger;
    private final CardCrypto crypto;
    private final OtpOutbox outbox;
    private final IssuerProperties props;
    private final Clock clock;
    private final TransactionTemplate tx;

    @PersistenceContext
    private EntityManager em;

    public AuthorizationService(PaymentAuthorizationRepository payments, CardRepository cards,
                                CardLimitRepository limits, AccountRepository accounts,
                                OtpChallengeRepository otps, WalletTokenRepository wallets, LedgerService ledger,
                                CardCrypto crypto, OtpOutbox outbox, IssuerProperties props, Clock clock,
                                PlatformTransactionManager transactionManager) {
        this.payments = payments;
        this.cards = cards;
        this.limits = limits;
        this.accounts = accounts;
        this.otps = otps;
        this.wallets = wallets;
        this.ledger = ledger;
        this.crypto = crypto;
        this.outbox = outbox;
        this.props = props;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // ------------------------------------------------------------------ autorisation

    public AuthorizationResponse authorize(AuthorizationRequest request) {
        try {
            return tx.execute(status -> doAuthorize(request));
        } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
            // Deux demandes simultanées avec le même transactionId : l'autre a gagné (clé primaire).
            // On relit son résultat au lieu de recommencer : un seul débit, la même réponse.
            return tx.execute(status -> replay(request));
        }
    }

    private AuthorizationResponse replay(AuthorizationRequest request) {
        PaymentAuthorization existing = payments.findById(request.transactionId())
                .orElseThrow(() -> Errors.serviceUnavailable("Conflit transitoire, réessayez la demande"));
        return replayExisting(existing, fingerprint(request));
    }

    private AuthorizationResponse replayExisting(PaymentAuthorization existing, String fingerprint) {
        // Un reversal reçu avant l'autorisation a laissé une transaction annulée : l'autorisation tardive est écartée.
        if (!existing.isReversedBeforeArrival() && !existing.getFingerprint().equals(fingerprint)) {
            throw Errors.idempotencyConflict();
        }
        return AuthorizationResponse.from(existing);
    }

    private AuthorizationResponse doAuthorize(AuthorizationRequest request) {
        Instant now = clock.instant();
        String fingerprint = fingerprint(request);

        // 1. Idempotence
        Optional<PaymentAuthorization> existing = payments.findById(request.transactionId());
        if (existing.isPresent()) {
            return replayExisting(existing.get(), fingerprint);
        }
        PaymentAuthorization pa = new PaymentAuthorization(request.transactionId(), request.merchantId(),
                request.merchantCountry(), request.amountCents(), request.currency(), request.channel(),
                fingerprint, now);
        // INSERT immédiat : la clé primaire tranche entre deux demandes simultanées.
        pa = payments.saveAndFlush(pa);

        // 2. Carte connue, CVV et expiration cohérents
        AuthorizationRequest.CardData data = request.card();
        Optional<Card> found = cards.findByPanHash(crypto.panHash(data.number()));
        if (found.isEmpty()) {
            return refuse(pa, DeclineCode.CARTE_BLOQUEE, now);
        }
        Card card = found.get();
        pa.attachCard(card);
        // Paiement par portefeuille mobile : le CVV n'est pas transmis (le portefeuille ne le conserve pas) ; la carte et
        // son expiration sont vérifiées, et le portefeuille doit être activé (contrôlé plus loin). Pour tous les
        // autres canaux, le CVV est obligatoire.
        boolean cvvOk = request.channel() == Channel.WALLET && data.cvv() == null
                || data.cvv() != null && crypto.cvvMatches(data.number(), card.getExpiryMonth(), card.getExpiryYear(), data.cvv());
        boolean dataMatches = cvvOk
                && card.getExpiryMonth() == data.expiryMonth() && card.getExpiryYear() == data.expiryYear();
        if (!dataMatches) {
            // CVV ou date fausse : signal typique de fraude. On ne dit pas lequel des deux est faux.
            return refuse(pa, DeclineCode.SUSPICION_FRAUDE, now);
        }

        // Verrou du compte : à partir d'ici, les vérifications et la réservation forment un seul bloc atomique.
        Account account = accounts.lockById(card.getAccountId()).orElseThrow();
        em.refresh(card);

        // 3 à 5. État, expiration, plafonds
        DeclineCode decline = evaluate(pa, card, account, now);
        if (decline != null) {
            return refuse(pa, decline, now);
        }

        // 6. OTP pour un paiement en ligne
        if (pa.getChannel() == Channel.ONLINE) {
            startOtp(pa, card, now);
            return AuthorizationResponse.from(pa);
        }

        // 7 et 8. Solde et réservation
        finalizeAuthorization(pa, account, now);
        return AuthorizationResponse.from(pa);
    }

    private AuthorizationResponse refuse(PaymentAuthorization pa, DeclineCode code, Instant now) {
        pa.refuse(code, now);
        log.info("Autorisation refusée : {}", code);
        return AuthorizationResponse.from(pa);
    }

    /** Étapes 3 à 5 : renvoie le code de refus, ou null si la carte peut payer ce montant. */
    private DeclineCode evaluate(PaymentAuthorization pa, Card card, Account account, Instant now) {
        if (pa.getChannel() == Channel.WALLET && !wallets.existsByCardIdAndStatus(card.getId(), WalletStatus.ACTIVE)) {
            return DeclineCode.SUSPICION_FRAUDE;
        }
        // 3. État
        if (card.getStatus() == CardStatus.EXPIRED) {
            return DeclineCode.CARTE_EXPIREE;
        }
        if (card.getStatus() != CardStatus.ACTIVE) {
            return DeclineCode.CARTE_BLOQUEE;
        }
        // 4. Expiration à l'instant exact de la demande
        if (card.isExpiredAt(now)) {
            card.markExpired();
            return DeclineCode.CARTE_EXPIREE;
        }
        if (card.getParentCardId() != null) {
            Card parent = cards.findById(card.getParentCardId()).orElse(null);
            if (parent == null || parent.getStatus() != CardStatus.ACTIVE) {
                return DeclineCode.CARTE_BLOQUEE;
            }
        }
        if (!pa.getCurrency().equals(account.getCurrency())) {
            throw Errors.validation("Devise non supportée par ce compte");
        }
        // 5. Plafonds
        long amount = pa.getAmountCents();
        CardLimit limit = limits.findById(card.getId())
                .orElseThrow(() -> new IllegalStateException("Plafonds manquants pour la carte"));
        if (card.getMaxAmountCents() != null && amount > card.getMaxAmountCents()) {
            return DeclineCode.PLAFOND_DEPASSE;
        }
        if (amount > limit.getPerTxCents()) {
            return DeclineCode.PLAFOND_DEPASSE;
        }
        Instant dayStart = now.truncatedTo(ChronoUnit.DAYS);
        Instant monthStart = ZonedDateTime.ofInstant(now, ZoneOffset.UTC).withDayOfMonth(1)
                .truncatedTo(ChronoUnit.DAYS).toInstant();
        long daySpent = payments.sumAmountSince(card.getId(), COUNTED, dayStart, pa.getTransactionId());
        if (daySpent + amount > limit.getDailyCents()) {
            return DeclineCode.PLAFOND_DEPASSE;
        }
        long monthSpent = payments.sumAmountSince(card.getId(), COUNTED, monthStart, pa.getTransactionId());
        if (monthSpent + amount > limit.getMonthlyCents()) {
            return DeclineCode.PLAFOND_DEPASSE;
        }
        return null;
    }

    /** Étapes 7 et 8, sous le verrou du compte : sans lui, deux paiements liraient le même solde. */
    private void finalizeAuthorization(PaymentAuthorization pa, Account account, Instant now) {
        long amount = pa.getAmountCents();
        if (account.available() < amount) {
            pa.refuse(DeclineCode.SOLDE_INSUFFISANT, now);
            return;
        }
        account.hold(amount);
        ledger.record(account, pa.getTransactionId(), pa.getTransactionId(), LedgerType.HOLD, amount, 0, amount, now);
        pa.authorize(crypto.newAuthorizationCode(), amount, now.plus(props.authorization().holdTtl()), now);
    }

    // ------------------------------------------------------------------ OTP

    private void startOtp(PaymentAuthorization pa, Card card, Instant now) {
        String code = crypto.newOtp();
        Instant expiresAt = now.plus(props.otp().validity());
        otps.save(new OtpChallenge(pa.getTransactionId(), crypto.otpHash(pa.getTransactionId(), code), expiresAt));
        pa.touch(now);
        OtpOutbox.Message message = new OtpOutbox.Message(pa.getTransactionId(), card.getHolderId(),
                card.maskedNumber(), pa.getAmountCents(), pa.getCurrency(), code, expiresAt);
        // Le message n'est envoyé qu'une fois la transaction validée en base.
        afterCommit(() -> outbox.publish(message));
    }

    public AuthorizationResponse validateOtp(UUID transactionId, String otp) {
        return tx.execute(status -> {
            PaymentAuthorization pa = payments.lockById(transactionId).orElseThrow(Errors::transactionNotFound);
            if (pa.getStatus() != AuthStatus.EN_ATTENTE) {
                return AuthorizationResponse.from(pa); // déjà tranchée : même réponse (idempotent)
            }
            Instant now = clock.instant();
            OtpChallenge challenge = otps.findById(transactionId).orElse(null);
            if (challenge == null || challenge.isExpiredAt(now)) {
                return refuseOtp(pa, challenge, now);
            }
            boolean ok = MessageDigest.isEqual(
                    crypto.otpHash(transactionId, otp).getBytes(StandardCharsets.UTF_8),
                    challenge.getCodeHash().getBytes(StandardCharsets.UTF_8));
            if (!ok) {
                // Contrat : un code incorrect est refusé tout de suite (un seul essai), sans seconde chance.
                return refuseOtp(pa, challenge, now);
            }
            otps.delete(challenge);
            afterCommit(() -> outbox.remove(transactionId));

            Card card = cards.findById(pa.getCardId()).orElseThrow();
            Account account = accounts.lockById(card.getAccountId()).orElseThrow();
            em.refresh(card);
            // L'état de la carte et les plafonds ont pu changer pendant la saisie du code : on revérifie.
            DeclineCode decline = evaluate(pa, card, account, now);
            if (decline != null) {
                return refuse(pa, decline, now);
            }
            finalizeAuthorization(pa, account, now);
            return AuthorizationResponse.from(pa);
        });
    }

    private AuthorizationResponse refuseOtp(PaymentAuthorization pa, OtpChallenge challenge, Instant now) {
        if (challenge != null) {
            otps.delete(challenge);
        }
        afterCommit(() -> outbox.remove(pa.getTransactionId()));
        return refuse(pa, DeclineCode.OTP_INVALIDE, now);
    }

    // ------------------------------------------------------------------ lecture

    public AuthorizationResponse get(UUID transactionId) {
        return tx.execute(status -> payments.findById(transactionId)
                .map(AuthorizationResponse::from)
                .orElseThrow(Errors::transactionNotFound));
    }

    // ------------------------------------------------------------------ outils

    private String fingerprint(AuthorizationRequest r) {
        return crypto.sha256Hex(r.transactionId() + "|" + r.merchantId() + "|" + r.amountCents() + "|"
                + r.currency() + "|" + r.channel() + "|" + crypto.panHash(r.card().number()));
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
