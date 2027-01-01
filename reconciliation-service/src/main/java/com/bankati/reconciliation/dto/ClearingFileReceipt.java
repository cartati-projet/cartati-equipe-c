package com.bankati.reconciliation.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.reconciliation.domain.BatchStatus;
import com.bankati.reconciliation.domain.ClearingBatch;

/** Accusé de réception (contrat). Pour le switch, RECONCILING est vu comme RECEIVED : l'énumération du contrat n'a que 3 valeurs. */
public record ClearingFileReceipt(UUID batchId, String status, Instant receivedAt) {

    public static ClearingFileReceipt from(ClearingBatch b) {
        String status = b.getStatus() == BatchStatus.RECONCILING ? BatchStatus.RECEIVED.name() : b.getStatus().name();
        return new ClearingFileReceipt(b.getBatchId(), status, b.getReceivedAt());
    }
}
