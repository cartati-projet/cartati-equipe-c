package com.bankati.reconciliation.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Un écart entre le fichier du switch et le journal de l'émetteur. Unique par (lot, transaction, type, nature). */
@Entity
@Table(name = "discrepancy")
public class Discrepancy {

    @Id
    private UUID id;

    @Column(name = "batch_id", nullable = false)
    private UUID batchId;

    @Column(name = "run_id", nullable = false)
    private UUID runId;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "transaction_id", nullable = false)
    private UUID transactionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private ItemType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false)
    private DiscrepancyKind kind;

    @Column(name = "clearing_amount_cents")
    private Long clearingAmountCents;

    @Column(name = "issuer_amount_cents")
    private Long issuerAmountCents;

    @Column(name = "detail", nullable = false, length = 500)
    private String detail;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private DiscrepancyStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolution_note", length = 500)
    private String resolutionNote;

    @Version
    private Long version;

    protected Discrepancy() {
    }

    public Discrepancy(UUID id, UUID batchId, UUID runId, LocalDate businessDate, UUID transactionId, ItemType type,
                       DiscrepancyKind kind, Long clearingAmountCents, Long issuerAmountCents, String detail,
                       Instant now) {
        this.id = id;
        this.batchId = batchId;
        this.runId = runId;
        this.businessDate = businessDate;
        this.transactionId = transactionId;
        this.type = type;
        this.kind = kind;
        this.clearingAmountCents = clearingAmountCents;
        this.issuerAmountCents = issuerAmountCents;
        this.detail = detail;
        this.status = DiscrepancyStatus.OPEN;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Une nouvelle comparaison revoit la même anomalie : on met à jour ses chiffres sans la dupliquer. */
    public void seenAgain(UUID runId, Long clearingAmountCents, Long issuerAmountCents, String detail, Instant now) {
        this.runId = runId;
        this.clearingAmountCents = clearingAmountCents;
        this.issuerAmountCents = issuerAmountCents;
        this.detail = detail;
        this.updatedAt = now;
        if (this.status == DiscrepancyStatus.AUTO_CLEARED) {
            // Réapparue après avoir disparu : elle redevient à traiter.
            this.status = DiscrepancyStatus.OPEN;
            this.resolvedAt = null;
        }
    }

    public void autoClear(UUID runId, Instant now) {
        this.status = DiscrepancyStatus.AUTO_CLEARED;
        this.runId = runId;
        this.updatedAt = now;
        this.resolvedAt = now;
    }

    public void resolve(UUID by, String note, Instant now) {
        this.status = DiscrepancyStatus.RESOLVED;
        this.resolvedBy = by;
        this.resolutionNote = note;
        this.resolvedAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getBatchId() { return batchId; }
    public UUID getRunId() { return runId; }
    public LocalDate getBusinessDate() { return businessDate; }
    public UUID getTransactionId() { return transactionId; }
    public ItemType getType() { return type; }
    public DiscrepancyKind getKind() { return kind; }
    public Long getClearingAmountCents() { return clearingAmountCents; }
    public Long getIssuerAmountCents() { return issuerAmountCents; }
    public String getDetail() { return detail; }
    public DiscrepancyStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public UUID getResolvedBy() { return resolvedBy; }
    public String getResolutionNote() { return resolutionNote; }
}
