package com.bankati.reconciliation.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.bankati.reconciliation.domain.BatchStatus;
import com.bankati.reconciliation.domain.ClearingBatch;

/** Vue d'un lot pour les agents : état, totaux et nombre d'écarts encore ouverts. */
public record BatchView(UUID batchId, LocalDate businessDate, int itemCount, long captureTotalCents,
                        long refundTotalCents, BatchStatus status, int attempts, String failureReason,
                        Instant receivedAt, Instant reconciledAt, long openDiscrepancies) {

    public static BatchView from(ClearingBatch b, long open) {
        return new BatchView(b.getBatchId(), b.getBusinessDate(), b.getItemCount(), b.getCaptureTotalCents(),
                b.getRefundTotalCents(), b.getStatus(), b.getAttempts(), b.getFailureReason(), b.getReceivedAt(),
                b.getReconciledAt(), open);
    }
}
