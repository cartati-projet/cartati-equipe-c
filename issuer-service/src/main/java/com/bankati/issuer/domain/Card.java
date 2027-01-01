package com.bankati.issuer.domain;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Carte émise. Le numéro complet n'est jamais conservé en clair : panHash sert à retrouver la carte,
 * panEncrypted à la restituer une seule fois à sa création. Le CVV n'est jamais stocké (il se recalcule).
 */
@Entity
@Table(name = "card")
public class Card {

    @Id
    private UUID id;

    @Column(name = "holder_id", nullable = false)
    private UUID holderId;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "parent_card_id")
    private UUID parentCardId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CardType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CardStatus status;

    @Column(name = "pan_hash", nullable = false)
    private String panHash;

    @Column(name = "pan_encrypted", nullable = false)
    private String panEncrypted;

    @Column(nullable = false)
    private String bin;

    @Column(nullable = false)
    private String last4;

    @Column(name = "expiry_month", nullable = false)
    private int expiryMonth;

    @Column(name = "expiry_year", nullable = false)
    private int expiryYear;

    @Column(name = "valid_until")
    private Instant validUntil;

    @Column(name = "single_use", nullable = false)
    private boolean singleUse;

    @Column(name = "max_amount_cents")
    private Long maxAmountCents;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Card() {
    }

    public Card(UUID holderId, UUID accountId, UUID parentCardId, CardType type, CardStatus status,
                String panHash, String panEncrypted, String bin, String last4,
                int expiryMonth, int expiryYear, Instant validUntil,
                boolean singleUse, Long maxAmountCents, Instant now) {
        this.id = UUID.randomUUID();
        this.holderId = holderId;
        this.accountId = accountId;
        this.parentCardId = parentCardId;
        this.type = type;
        this.status = status;
        this.panHash = panHash;
        this.panEncrypted = panEncrypted;
        this.bin = bin;
        this.last4 = last4;
        this.expiryMonth = expiryMonth;
        this.expiryYear = expiryYear;
        this.validUntil = validUntil;
        this.singleUse = singleUse;
        this.maxAmountCents = maxAmountCents;
        this.createdAt = now;
    }

    /** Premier instant où la carte n'est plus valable : fin de validité, ou début du mois suivant la date imprimée. */
    public Instant expiresAt() {
        if (validUntil != null) {
            return validUntil;
        }
        return YearMonth.of(expiryYear, expiryMonth).plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    /** Vrai à l'instant exact de fin de validité : une carte qui expire à 12:00:00 est refusée à 12:00:00. */
    public boolean isExpiredAt(Instant instant) {
        return !instant.isBefore(expiresAt());
    }

    public String maskedNumber() {
        return bin + "******" + last4;
    }

    public void activate() { this.status = CardStatus.ACTIVE; }
    public void block() { this.status = CardStatus.BLOCKED; }
    public void close() { this.status = CardStatus.CLOSED; }
    public void markExpired() { this.status = CardStatus.EXPIRED; }

    public UUID getId() { return id; }
    public UUID getHolderId() { return holderId; }
    public UUID getAccountId() { return accountId; }
    public UUID getParentCardId() { return parentCardId; }
    public CardType getType() { return type; }
    public CardStatus getStatus() { return status; }
    public String getPanHash() { return panHash; }
    public String getPanEncrypted() { return panEncrypted; }
    public String getBin() { return bin; }
    public String getLast4() { return last4; }
    public int getExpiryMonth() { return expiryMonth; }
    public int getExpiryYear() { return expiryYear; }
    public Instant getValidUntil() { return validUntil; }
    public boolean isSingleUse() { return singleUse; }
    public Long getMaxAmountCents() { return maxAmountCents; }
    public Instant getCreatedAt() { return createdAt; }
}
