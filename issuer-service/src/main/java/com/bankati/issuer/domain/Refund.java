package com.bankati.issuer.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Remboursement. refundId (généré par l'équipe A) est la clé d'idempotence : crédité une seule fois. */
@Entity
@Table(name = "refund")
public class Refund {

    @Id
    @Column(name = "refund_id")
    private UUID refundId;

    @Column(name = "transaction_id", nullable = false)
    private UUID transactionId;

    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Refund() {
    }

    public Refund(UUID refundId, UUID transactionId, long amountCents, Instant now) {
        this.refundId = refundId;
        this.transactionId = transactionId;
        this.amountCents = amountCents;
        this.createdAt = now;
    }

    public UUID getRefundId() { return refundId; }
    public UUID getTransactionId() { return transactionId; }
    public long getAmountCents() { return amountCents; }
    public Instant getCreatedAt() { return createdAt; }
}
