package com.bankati.reconciliation.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Une ligne du fichier de compensation. Le numéro de carte est masqué (6 premiers et 4 derniers chiffres). */
@Entity
@Table(name = "clearing_item")
public class ClearingItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_id", nullable = false)
    private UUID batchId;

    @Column(name = "line_no", nullable = false)
    private int lineNo;

    @Column(name = "transaction_id", nullable = false)
    private UUID transactionId;

    @Column(name = "authorization_code", length = 32)
    private String authorizationCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private ItemType type;

    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "card_masked", nullable = false, length = 16)
    private String cardMasked;

    @Column(name = "merchant_id", nullable = false)
    private UUID merchantId;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected ClearingItem() {
    }

    public ClearingItem(UUID batchId, int lineNo, UUID transactionId, String authorizationCode, ItemType type,
                        long amountCents, String currency, String cardMasked, UUID merchantId, String status,
                        Instant occurredAt) {
        this.batchId = batchId;
        this.lineNo = lineNo;
        this.transactionId = transactionId;
        this.authorizationCode = authorizationCode;
        this.type = type;
        this.amountCents = amountCents;
        this.currency = currency;
        this.cardMasked = cardMasked;
        this.merchantId = merchantId;
        this.status = status;
        this.occurredAt = occurredAt;
    }

    public UUID getBatchId() { return batchId; }
    public int getLineNo() { return lineNo; }
    public UUID getTransactionId() { return transactionId; }
    public String getAuthorizationCode() { return authorizationCode; }
    public ItemType getType() { return type; }
    public long getAmountCents() { return amountCents; }
    public String getCurrency() { return currency; }
    public String getCardMasked() { return cardMasked; }
    public UUID getMerchantId() { return merchantId; }
    public String getStatus() { return status; }
    public Instant getOccurredAt() { return occurredAt; }
}
