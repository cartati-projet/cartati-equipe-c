package com.bankati.issuer.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.config.IssuerProperties;
import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.AccountKind;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardLimit;
import com.bankati.issuer.domain.CardStatus;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Holder;
import com.bankati.issuer.domain.LedgerType;
import com.bankati.issuer.domain.WalletStatus;
import com.bankati.issuer.domain.WalletToken;
import com.bankati.issuer.dto.AccountResponse;
import com.bankati.issuer.dto.CardCreatedResponse;
import com.bankati.issuer.dto.CardResponse;
import com.bankati.issuer.dto.CreateCardRequest;
import com.bankati.issuer.dto.UpdateLimitsRequest;
import com.bankati.issuer.exception.Errors;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.CardLimitRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.repository.WalletTokenRepository;
import com.bankati.issuer.security.AuthenticatedUser;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Émission et gestion des cartes : classique, prépayée, virtuelle, et association au portefeuille mobile.
 * Les méthodes publiques sont appelées de l'extérieur (contrôleurs), donc le proxy @Transactional s'applique.
 */
@Service
public class CardService {

    /** Durée maximale d'une carte virtuelle : « quelques heures » dans le cahier des charges, large marge ici. */
    private static final Duration MAX_VIRTUAL_LIFETIME = Duration.ofDays(7);

    private final CardRepository cards;
    private final CardLimitRepository limits;
    private final AccountRepository accounts;
    private final WalletTokenRepository wallets;
    private final AccessService access;
    private final LedgerService ledger;
    private final CardCrypto crypto;
    private final IssuerProperties props;
    private final Clock clock;

    @PersistenceContext
    private EntityManager em;

    public CardService(CardRepository cards, CardLimitRepository limits, AccountRepository accounts,
                       WalletTokenRepository wallets, AccessService access, LedgerService ledger,
                       CardCrypto crypto, IssuerProperties props, Clock clock) {
        this.cards = cards;
        this.limits = limits;
        this.accounts = accounts;
        this.wallets = wallets;
        this.access = access;
        this.ledger = ledger;
        this.crypto = crypto;
        this.props = props;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ création

    @Transactional
    public CardCreatedResponse create(AuthenticatedUser user, CreateCardRequest request) {
        Instant now = clock.instant();
        return switch (request.type()) {
            case CLASSIC -> createClassic(user, request, now);
            case PREPAID -> createPrepaid(user, request, now);
            case VIRTUAL -> createVirtual(user, request, now);
        };
    }

    private CardCreatedResponse createClassic(AuthenticatedUser user, CreateCardRequest request, Instant now) {
        access.requireStaff(user);
        if (request.accountId() == null) {
            throw Errors.validation("accountId est obligatoire pour une carte classique");
        }
        Account account = access.account(request.accountId(), user);
        if (account.getKind() != AccountKind.MAIN) {
            throw Errors.unprocessable("INVALID_ACCOUNT", "Une carte classique se rattache à un compte principal");
        }
        ZonedDateTime expiry = now.atZone(ZoneOffset.UTC).plusYears(props.card().validityYears());
        return issue(account.getHolderId(), account.getId(), null, CardType.CLASSIC, CardStatus.INACTIVE,
                expiry.getMonthValue(), expiry.getYear(), null, false, null, request, true, now);
    }

    private CardCreatedResponse createPrepaid(AuthenticatedUser user, CreateCardRequest request, Instant now) {
        access.requireStaff(user);
        if (request.holderId() == null) {
            throw Errors.validation("holderId est obligatoire pour une carte prépayée");
        }
        Holder holder = access.holder(request.holderId(), user);
        List<Account> mains = accounts.findByHolderIdAndKind(holder.getId(), AccountKind.MAIN);
        if (mains.isEmpty()) {
            throw Errors.unprocessable("NO_MAIN_ACCOUNT", "Le porteur n'a pas de compte principal");
        }
        Account main = mains.get(0);
        Account prepaid = accounts.save(new Account(holder.getId(), AccountKind.PREPAID, main.getCurrency(), now));
        long initial = request.initialTopUpCents() == null ? 0 : request.initialTopUpCents();
        if (initial > 0) {
            moveFunds(main.getId(), prepaid.getId(), initial, now);
        }
        ZonedDateTime expiry = now.atZone(ZoneOffset.UTC).plusYears(props.card().validityYears());
        return issue(holder.getId(), prepaid.getId(), null, CardType.PREPAID, CardStatus.INACTIVE,
                expiry.getMonthValue(), expiry.getYear(), null, false, null, request, true, now);
    }

    private CardCreatedResponse createVirtual(AuthenticatedUser user, CreateCardRequest request, Instant now) {
        if (request.parentCardId() == null || request.validUntil() == null || request.maxAmountCents() == null) {
            throw Errors.validation("parentCardId, validUntil et maxAmountCents sont obligatoires pour une carte virtuelle");
        }
        Card parent = access.card(request.parentCardId(), user);
        if (parent.getType() == CardType.VIRTUAL || parent.getStatus() != CardStatus.ACTIVE) {
            throw Errors.conflict("PARENT_CARD_NOT_ACTIVE", "La carte mère doit être une carte active non virtuelle");
        }
        Instant validUntil = request.validUntil();
        if (!validUntil.isAfter(now) || validUntil.isAfter(now.plus(MAX_VIRTUAL_LIFETIME))) {
            throw Errors.validation("validUntil doit être dans le futur et dans les 7 jours");
        }
        ZonedDateTime expiry = validUntil.atZone(ZoneOffset.UTC);
        boolean singleUse = Boolean.TRUE.equals(request.singleUse());
        // Carte virtuelle : active tout de suite, rattachée au compte de la carte mère.
        return issue(parent.getHolderId(), parent.getAccountId(), parent.getId(), CardType.VIRTUAL, CardStatus.ACTIVE,
                expiry.getMonthValue(), expiry.getYear(), validUntil, singleUse, request.maxAmountCents(),
                request, user.isStaff(), now);
    }

    private CardCreatedResponse issue(UUID holderId, UUID accountId, UUID parentId, CardType type, CardStatus status,
                                      int expiryMonth, int expiryYear, Instant validUntil, boolean singleUse,
                                      Long maxAmount, CreateCardRequest request, boolean limitsFromRequest, Instant now) {
        String pan = nextPan();
        Card card = cards.save(new Card(holderId, accountId, parentId, type, status, crypto.panHash(pan),
                crypto.encryptPan(pan), pan.substring(0, 6), pan.substring(12), expiryMonth, expiryYear,
                validUntil, singleUse, maxAmount, now));

        IssuerProperties.Card defaults = props.card();
        long perTx = defaults.defaultPerTxCents();
        long daily = defaults.defaultDailyCents();
        long monthly = defaults.defaultMonthlyCents();
        if (limitsFromRequest) {
            perTx = request.perTxCents() != null ? request.perTxCents() : perTx;
            daily = request.dailyCents() != null ? request.dailyCents() : daily;
            monthly = request.monthlyCents() != null ? request.monthlyCents() : monthly;
        }
        validateLimitOrder(perTx, daily, monthly);
        CardLimit limit = limits.save(new CardLimit(card.getId(), perTx, daily, monthly));

        String cvv = crypto.cvv(pan, expiryMonth, expiryYear);
        return new CardCreatedResponse(CardResponse.from(card, limit, false), pan, cvv);
    }

    /** Numéro à 16 chiffres : BIN (6) + identifiant issu d'une séquence en base (9) + chiffre de Luhn (1). */
    private String nextPan() {
        Number seq = (Number) em.createNativeQuery("select nextval('card_number_seq')").getSingleResult();
        String body = props.card().bin() + String.format("%09d", seq.longValue());
        if (body.length() != 15) {
            throw new IllegalStateException("Séquence de numéros de carte épuisée ou BIN invalide");
        }
        return body + Luhn.checkDigit(body);
    }

    // ------------------------------------------------------------------ consultation

    @Transactional(readOnly = true)
    public List<CardResponse> list(AuthenticatedUser user, UUID holderId) {
        List<Card> found;
        if (user.isStaff()) {
            found = holderId == null ? cards.findAllByOrderByCreatedAtDesc()
                    : cards.findByHolderIdOrderByCreatedAtDesc(access.holder(holderId, user).getId());
        } else {
            found = cards.findByHolderIdOrderByCreatedAtDesc(access.holderOfUser(user).getId());
        }
        List<CardResponse> views = new ArrayList<>();
        for (Card card : found) {
            views.add(view(card));
        }
        return views;
    }

    @Transactional(readOnly = true)
    public CardResponse get(AuthenticatedUser user, UUID cardId) {
        return view(access.card(cardId, user));
    }

    private CardResponse view(Card card) {
        CardLimit limit = limits.findById(card.getId()).orElse(null);
        boolean wallet = wallets.existsByCardIdAndStatus(card.getId(), WalletStatus.ACTIVE);
        return CardResponse.from(card, limit, wallet);
    }

    // ------------------------------------------------------------------ états

    @Transactional
    public CardResponse activate(AuthenticatedUser user, UUID cardId) {
        Card card = lockedCard(user, cardId);
        if (card.getStatus() == CardStatus.ACTIVE) {
            return view(card);
        }
        if (card.getStatus() != CardStatus.INACTIVE) {
            throw Errors.conflict("INVALID_CARD_STATE", "Seule une carte inactive peut être activée");
        }
        card.activate();
        return view(card);
    }

    /** Opposition : le porteur ou la banque bloque la carte. Idempotent. */
    @Transactional
    public CardResponse block(AuthenticatedUser user, UUID cardId) {
        Card card = lockedCard(user, cardId);
        switch (card.getStatus()) {
            case BLOCKED -> { }
            case ACTIVE, INACTIVE -> card.block();
            default -> throw Errors.conflict("INVALID_CARD_STATE", "Une carte expirée ou fermée ne peut plus être bloquée");
        }
        return view(card);
    }

    /** Déblocage : réservé à la banque (un porteur qui fait opposition ne se débloque pas seul). */
    @Transactional
    public CardResponse unblock(AuthenticatedUser user, UUID cardId) {
        access.requireStaff(user);
        Card card = lockedCard(user, cardId);
        if (card.getStatus() == CardStatus.ACTIVE) {
            return view(card);
        }
        if (card.getStatus() != CardStatus.BLOCKED) {
            throw Errors.conflict("INVALID_CARD_STATE", "Seule une carte bloquée peut être débloquée");
        }
        if (card.isExpiredAt(clock.instant())) {
            card.markExpired();
            throw Errors.conflict("INVALID_CARD_STATE", "La carte est expirée");
        }
        card.activate();
        return view(card);
    }

    /**
     * Charge la carte en prenant le verrou de son compte : un changement d'état et une autorisation
     * en cours sur le même compte s'exécutent l'un après l'autre.
     */
    private Card lockedCard(AuthenticatedUser user, UUID cardId) {
        Card card = access.card(cardId, user);
        accounts.lockById(card.getAccountId());
        em.refresh(card);
        return card;
    }

    // ------------------------------------------------------------------ plafonds

    @Transactional
    public CardResponse updateLimits(AuthenticatedUser user, UUID cardId, UpdateLimitsRequest request) {
        Card card = access.card(cardId, user);
        CardLimit limit = limits.findById(card.getId())
                .orElseThrow(() -> Errors.notFound("CARD_NOT_FOUND", "Carte introuvable"));
        boolean ceilingsGiven = request.perTxCeilingCents() != null || request.dailyCeilingCents() != null
                || request.monthlyCeilingCents() != null;
        if (ceilingsGiven) {
            access.requireStaff(user);
            limit.setCeilings(
                    request.perTxCeilingCents() != null ? request.perTxCeilingCents() : limit.getPerTxCeilingCents(),
                    request.dailyCeilingCents() != null ? request.dailyCeilingCents() : limit.getDailyCeilingCents(),
                    request.monthlyCeilingCents() != null ? request.monthlyCeilingCents() : limit.getMonthlyCeilingCents());
        }
        validateLimitOrder(request.perTxCents(), request.dailyCents(), request.monthlyCents());
        if (request.perTxCents() > limit.getPerTxCeilingCents()
                || request.dailyCents() > limit.getDailyCeilingCents()
                || request.monthlyCents() > limit.getMonthlyCeilingCents()) {
            throw Errors.unprocessable("LIMIT_ABOVE_CEILING", "Un plafond dépasse le maximum autorisé par la banque");
        }
        limit.setCurrent(request.perTxCents(), request.dailyCents(), request.monthlyCents());
        return view(card);
    }

    private static void validateLimitOrder(long perTx, long daily, long monthly) {
        if (perTx > daily || daily > monthly) {
            throw Errors.unprocessable("INVALID_LIMITS", "Il faut : par transaction <= journalier <= mensuel");
        }
    }

    // ------------------------------------------------------------------ recharge (prépayée)

    @Transactional
    public AccountResponse topUp(AuthenticatedUser user, UUID cardId, long amountCents) {
        Card card = access.card(cardId, user);
        if (card.getType() != CardType.PREPAID) {
            throw Errors.conflict("NOT_PREPAID", "Seule une carte prépayée se recharge");
        }
        if (card.getStatus() == CardStatus.CLOSED || card.getStatus() == CardStatus.EXPIRED) {
            throw Errors.conflict("INVALID_CARD_STATE", "Carte fermée ou expirée");
        }
        List<Account> mains = accounts.findByHolderIdAndKind(card.getHolderId(), AccountKind.MAIN);
        if (mains.isEmpty()) {
            throw Errors.unprocessable("NO_MAIN_ACCOUNT", "Le porteur n'a pas de compte principal");
        }
        UUID mainId = mains.get(0).getId();
        moveFunds(mainId, card.getAccountId(), amountCents, clock.instant());
        return AccountResponse.from(accounts.findById(card.getAccountId()).orElseThrow());
    }

    /**
     * Vire un montant du compte principal vers le compte prépayé, en une seule transaction.
     * Les deux comptes sont verrouillés dans un ordre fixe (identifiant croissant) : une recharge et
     * un paiement simultanés, ou deux recharges croisées, ne peuvent pas se bloquer mutuellement.
     */
    private void moveFunds(UUID fromId, UUID toId, long amountCents, Instant now) {
        UUID first = fromId.compareTo(toId) < 0 ? fromId : toId;
        UUID second = first.equals(fromId) ? toId : fromId;
        Account a1 = accounts.lockById(first).orElseThrow();
        Account a2 = accounts.lockById(second).orElseThrow();
        Account from = a1.getId().equals(fromId) ? a1 : a2;
        Account to = a1.getId().equals(toId) ? a1 : a2;
        if (from.available() < amountCents) {
            throw Errors.unprocessable("INSUFFICIENT_FUNDS", "Solde disponible insuffisant pour la recharge");
        }
        from.debit(amountCents);
        to.credit(amountCents);
        UUID refId = UUID.randomUUID();
        ledger.record(from, null, refId, LedgerType.TOPUP, amountCents, -amountCents, 0, now);
        ledger.record(to, null, refId, LedgerType.TOPUP, amountCents, amountCents, 0, now);
    }

    // ------------------------------------------------------------------ portefeuille mobile (bonus)

    /** Ce qu'il faut confier au coffre de jetons du switch. Le numéro n'apparaît jamais dans toString(). */
    public record WalletMaterial(String pan, int expiryMonth, int expiryYear) {
        @Override
        public String toString() {
            return "WalletMaterial[***]";
        }
    }

    /** Vérifie que la carte peut entrer dans le portefeuille et rend ce qu'il faut tokeniser. */
    @Transactional(readOnly = true)
    public WalletMaterial walletMaterial(AuthenticatedUser user, UUID cardId) {
        Card card = access.card(cardId, user);
        if (card.getStatus() != CardStatus.ACTIVE) {
            throw Errors.conflict("INVALID_CARD_STATE", "La carte doit être active pour entrer dans le portefeuille");
        }
        return new WalletMaterial(crypto.decryptPan(card.getPanEncrypted()), card.getExpiryMonth(), card.getExpiryYear());
    }

    /**
     * Mémorise que la carte est autorisée sur le canal WALLET. Le jeton lui-même est créé par le switch
     * (voir WalletService) ; ici on ne garde que cet état, que l'autorisation consulte à chaque paiement WALLET.
     */
    @Transactional
    public CardResponse addToWallet(AuthenticatedUser user, UUID cardId) {
        Card card = lockedCard(user, cardId);
        if (card.getStatus() != CardStatus.ACTIVE) {
            throw Errors.conflict("INVALID_CARD_STATE", "La carte doit être active pour entrer dans le portefeuille");
        }
        if (!wallets.existsByCardIdAndStatus(cardId, WalletStatus.ACTIVE)) {
            wallets.save(new WalletToken(cardId, clock.instant()));
        }
        return view(card);
    }

    @Transactional
    public CardResponse removeFromWallet(AuthenticatedUser user, UUID cardId) {
        Card card = lockedCard(user, cardId);
        wallets.findByCardIdAndStatus(cardId, WalletStatus.ACTIVE).forEach(WalletToken::revoke);
        return view(card);
    }
}
