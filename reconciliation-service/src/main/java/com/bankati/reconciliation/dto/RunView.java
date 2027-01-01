package com.bankati.reconciliation.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.reconciliation.domain.ReconciliationRun;

/** Résultat d'une comparaison. difference* = émetteur moins switch : positif si la banque a enregistré plus que le switch. */
public record RunView(UUID id, UUID batchId, Instant startedAt, Instant finishedAt, int clearingOperations,
                      int issuerOperations, int matchedOperations, int discrepancies, long clearingCaptureCents,
                      long issuerCaptureCents, long captureDifferenceCents, long clearingRefundCents,
                      long issuerRefundCents, long refundDifferenceCents) {

    public static RunView from(ReconciliationRun r) {
        return new RunView(r.getId(), r.getBatchId(), r.getStartedAt(), r.getFinishedAt(), r.getClearingCount(),
                r.getIssuerCount(), r.getMatchedCount(), r.getDiscrepancyCount(), r.getClearingCaptureCents(),
                r.getIssuerCaptureCents(), r.getIssuerCaptureCents() - r.getClearingCaptureCents(),
                r.getClearingRefundCents(), r.getIssuerRefundCents(),
                r.getIssuerRefundCents() - r.getClearingRefundCents());
    }
}
