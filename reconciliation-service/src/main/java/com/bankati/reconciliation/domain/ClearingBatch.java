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

/** Un fichier de compensation reçu du switch. batchId (fourni par l'équipe B) est la clé d'idempotence. */
@Entity
@Table(name = "clearing_batch")
public class ClearingBatch {

    @Id
    @Column(name = "batch_id")
    private UUID batchId;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "item_count", nullable = false)
    private int itemCount;

    @Column(name = "capture_total_cents", nullable = false)
    private long captureTotalCents;

    @Column(name = "refund_total_cents", nullable = false)
    private long refundTotalCents;

    @Column(name = "sha256", nullable = false, length = 64)
    private String sha256;

    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private BatchStatus status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "reconciled_at")
    private Instant reconciledAt;

    /** Long (pas long) : null = entité neuve, donc INSERT et non fusion silencieuse d'un lot déjà enregistré. */
    @Version
    private Long version;

    protected ClearingBatch() {
    }

    public ClearingBatch(UUID batchId, LocalDate businessDate, int itemCount, long captureTotalCents,
                         long refundTotalCents, String sha256, Instant generatedAt, Instant now) {
        this.batchId = batchId;
        this.businessDate = businessDate;
        this.itemCount = itemCount;
        this.captureTotalCents = captureTotalCents;
        this.refundTotalCents = refundTotalCents;
        this.sha256 = sha256;
        this.generatedAt = generatedAt;
        this.receivedAt = now;
        this.status = BatchStatus.RECEIVED;
        this.attempts = 0;
    }

    public void markReconciled(Instant now) {
        this.status = BatchStatus.RECONCILED;
        this.reconciledAt = now;
        this.failureReason = null;
    }

    public void markFailed(String reason) {
        this.status = BatchStatus.FAILED;
        this.failureReason = reason == null ? null : reason.substring(0, Math.min(reason.length(), 500));
    }

    public UUID getBatchId() { return batchId; }
    public LocalDate getBusinessDate() { return businessDate; }
    public int getItemCount() { return itemCount; }
    public long getCaptureTotalCents() { return captureTotalCents; }
    public long getRefundTotalCents() { return refundTotalCents; }
    public String getSha256() { return sha256; }
    public Instant getGeneratedAt() { return generatedAt; }
    public Instant getReceivedAt() { return receivedAt; }
    public BatchStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getLastAttemptAt() { return lastAttemptAt; }
    public String getFailureReason() { return failureReason; }
    public Instant getReconciledAt() { return reconciledAt; }
}
