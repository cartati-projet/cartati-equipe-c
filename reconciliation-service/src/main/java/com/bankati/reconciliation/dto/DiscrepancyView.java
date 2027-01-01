package com.bankati.reconciliation.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.bankati.reconciliation.domain.Discrepancy;
import com.bankati.reconciliation.domain.DiscrepancyKind;
import com.bankati.reconciliation.domain.DiscrepancyStatus;
import com.bankati.reconciliation.domain.ItemType;

public record DiscrepancyView(UUID id, UUID batchId, LocalDate businessDate, UUID transactionId, ItemType type,
                              DiscrepancyKind kind, Long clearingAmountCents, Long issuerAmountCents, String detail,
                              DiscrepancyStatus status, Instant createdAt, Instant resolvedAt, UUID resolvedBy,
                              String resolutionNote) {

    public static DiscrepancyView from(Discrepancy d) {
        return new DiscrepancyView(d.getId(), d.getBatchId(), d.getBusinessDate(), d.getTransactionId(), d.getType(),
                d.getKind(), d.getClearingAmountCents(), d.getIssuerAmountCents(), d.getDetail(), d.getStatus(),
                d.getCreatedAt(), d.getResolvedAt(), d.getResolvedBy(), d.getResolutionNote());
    }
}
