package com.bankati.issuer.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Ligne du journal comptable. Ajout seul : aucune méthode ne la modifie.
 * Invariant testé : solde du compte = somme des balance_delta, provision = somme des reserved_delta.
 */
@Entity
@Table(name = "ledger_entry")
public class LedgerEntry {

    @Id
    private UUID id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "transaction_id")
    private UUID transactionId;

    /** Identifiant de l'opération : transactionId, refundId ou identifiant de recharge. */
    @Column(name = "ref_id", nullable = false)
    private UUID refId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LedgerType type;

    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Column(name = "balance_delta_cents", nullable = false)
    private long balanceDeltaCents;

    @Column(name = "reserved_delta_cents", nullable = false)
    private long reservedDeltaCents;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected LedgerEntry() {
    }

    public LedgerEntry(UUID accountId, UUID transactionId, UUID refId, LedgerType type, long amountCents,
                       long balanceDelta, long reservedDelta, Instant now) {
        this.id = UUID.randomUUID();
        this.accountId = accountId;
        this.transactionId = transactionId;
        this.refId = refId;
        this.type = type;
        this.amountCents = amountCents;
        this.balanceDeltaCents = balanceDelta;
        this.reservedDeltaCents = reservedDelta;
        this.createdAt = now;
    }

    public UUID getId() { return id; }
    public UUID getAccountId() { return accountId; }
    public UUID getTransactionId() { return transactionId; }
    public UUID getRefId() { return refId; }
    public LedgerType getType() { return type; }
    public long getAmountCents() { return amountCents; }
    public long getBalanceDeltaCents() { return balanceDeltaCents; }
    public long getReservedDeltaCents() { return reservedDeltaCents; }
    public Instant getCreatedAt() { return createdAt; }
}
