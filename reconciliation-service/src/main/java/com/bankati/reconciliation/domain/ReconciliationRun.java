package com.bankati.reconciliation.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Résultat d'une comparaison (un lot peut être comparé plusieurs fois : reprise après panne, relance manuelle). */
@Entity
@Table(name = "reconciliation_run")
public class ReconciliationRun {

    @Id
    private UUID id;

    @Column(name = "batch_id", nullable = false)
    private UUID batchId;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at", nullable = false)
    private Instant finishedAt;

    @Column(name = "clearing_count", nullable = false)
    private int clearingCount;

    @Column(name = "issuer_count", nullable = false)
    private int issuerCount;

    @Column(name = "matched_count", nullable = false)
    private int matchedCount;

    @Column(name = "discrepancy_count", nullable = false)
    private int discrepancyCount;

    @Column(name = "clearing_capture_cents", nullable = false)
    private long clearingCaptureCents;

    @Column(name = "clearing_refund_cents", nullable = false)
    private long clearingRefundCents;

    @Column(name = "issuer_capture_cents", nullable = false)
    private long issuerCaptureCents;

    @Column(name = "issuer_refund_cents", nullable = false)
    private long issuerRefundCents;

    protected ReconciliationRun() {
    }

    public ReconciliationRun(UUID id, UUID batchId, LocalDate businessDate, Instant startedAt, Instant finishedAt,
                             int clearingCount, int issuerCount, int matchedCount, int discrepancyCount,
                             long clearingCaptureCents, long clearingRefundCents, long issuerCaptureCents,
                             long issuerRefundCents) {
        this.id = id;
        this.batchId = batchId;
        this.businessDate = businessDate;
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
        this.clearingCount = clearingCount;
        this.issuerCount = issuerCount;
        this.matchedCount = matchedCount;
        this.discrepancyCount = discrepancyCount;
        this.clearingCaptureCents = clearingCaptureCents;
        this.clearingRefundCents = clearingRefundCents;
        this.issuerCaptureCents = issuerCaptureCents;
        this.issuerRefundCents = issuerRefundCents;
    }

    public UUID getId() { return id; }
    public UUID getBatchId() { return batchId; }
    public LocalDate getBusinessDate() { return businessDate; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public int getClearingCount() { return clearingCount; }
    public int getIssuerCount() { return issuerCount; }
    public int getMatchedCount() { return matchedCount; }
    public int getDiscrepancyCount() { return discrepancyCount; }
    public long getClearingCaptureCents() { return clearingCaptureCents; }
    public long getClearingRefundCents() { return clearingRefundCents; }
    public long getIssuerCaptureCents() { return issuerCaptureCents; }
    public long getIssuerRefundCents() { return issuerRefundCents; }
}
