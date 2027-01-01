package com.bankati.issuer.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Une transaction côté émetteur. La clé primaire est le transactionId généré par l'équipe A :
 * c'est ce qui rend l'autorisation idempotente (impossible d'en créer deux pour le même identifiant).
 */
@Entity
@Table(name = "payment_authorization")
public class PaymentAuthorization {

    @Id
    @Column(name = "transaction_id")
    private UUID transactionId;

    @Column(name = "card_id")
    private UUID cardId;

    @Column(name = "account_id")
    private UUID accountId;

    @Column(name = "merchant_id")
    private UUID merchantId;

    @Column(name = "merchant_country")
    private String merchantCountry;

    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Column(nullable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Channel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AuthStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "decline_code")
    private DeclineCode declineCode;

    @Column(name = "authorization_code")
    private String authorizationCode;

    /** Empreinte de la demande : détecte une même clé d'idempotence réutilisée avec un autre contenu. */
    @Column(nullable = false)
    private String fingerprint;

    @Column(name = "held_cents", nullable = false)
    private long heldCents;

    @Column(name = "captured_cents", nullable = false)
    private long capturedCents;

    @Column(name = "refunded_cents", nullable = false)
    private long refundedCents;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    /** Wrapper (et non long) pour que JPA reconnaisse une entité neuve (version null) et fasse un simple INSERT. */
    @Version
    private Long version;

    protected PaymentAuthorization() {
    }

    public PaymentAuthorization(UUID transactionId, UUID merchantId, String merchantCountry, long amountCents,
                                String currency, Channel channel, String fingerprint, Instant now) {
        this.transactionId = transactionId;
        this.merchantId = merchantId;
        this.merchantCountry = merchantCountry;
        this.amountCents = amountCents;
        this.currency = currency;
        this.channel = channel;
        this.fingerprint = fingerprint;
        this.status = AuthStatus.EN_ATTENTE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Transaction « fantôme » créée par un reversal reçu avant l'autorisation : elle bloque toute autorisation tardive. */
    public static PaymentAuthorization reversedBeforeArrival(UUID transactionId, Instant now) {
        PaymentAuthorization pa = new PaymentAuthorization(transactionId, null, null, 0, "MAD",
                Channel.ONLINE, REVERSED_MARKER, now);
        pa.status = AuthStatus.ANNULEE;
        pa.declineCode = DeclineCode.BANQUE_INDISPONIBLE;
        return pa;
    }

    public static final String REVERSED_MARKER = "REVERSED_BEFORE_ARRIVAL";

    /** Vrai pour la transaction « fantôme » créée par un reversal arrivé avant l'autorisation. */
    public boolean isReversedBeforeArrival() {
        return REVERSED_MARKER.equals(fingerprint);
    }

    public void attachCard(Card card) {
        this.cardId = card.getId();
        this.accountId = card.getAccountId();
    }

    public void touch(Instant now) { this.updatedAt = now; }

    public void refuse(DeclineCode code, Instant now) {
        this.status = AuthStatus.REFUSEE;
        this.declineCode = code;
        this.updatedAt = now;
    }

    public void authorize(String code, long held, Instant expiresAt, Instant now) {
        this.status = AuthStatus.AUTORISEE;
        this.declineCode = null;
        this.authorizationCode = code;
        this.heldCents = held;
        this.expiresAt = expiresAt;
        this.updatedAt = now;
    }

    public void cancel(Instant now) {
        this.status = AuthStatus.ANNULEE;
        this.heldCents = 0;
        this.updatedAt = now;
    }

    public void capture(long amount, Instant now) {
        this.status = AuthStatus.CAPTUREE;
        this.capturedCents = amount;
        this.heldCents = 0;
        this.updatedAt = now;
    }

    public void refund(long amount, Instant now) {
        this.status = AuthStatus.REMBOURSEE;
        this.refundedCents += amount;
        this.updatedAt = now;
    }

    public long remainingRefundableCents() {
        return capturedCents - refundedCents;
    }

    public UUID getTransactionId() { return transactionId; }
    public UUID getCardId() { return cardId; }
    public UUID getAccountId() { return accountId; }
    public UUID getMerchantId() { return merchantId; }
    public String getMerchantCountry() { return merchantCountry; }
    public long getAmountCents() { return amountCents; }
    public String getCurrency() { return currency; }
    public Channel getChannel() { return channel; }
    public AuthStatus getStatus() { return status; }
    public DeclineCode getDeclineCode() { return declineCode; }
    public String getAuthorizationCode() { return authorizationCode; }
    public String getFingerprint() { return fingerprint; }
    public long getHeldCents() { return heldCents; }
    public long getCapturedCents() { return capturedCents; }
    public long getRefundedCents() { return refundedCents; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getExpiresAt() { return expiresAt; }
}
