package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.LedgerEntry;
import com.bankati.issuer.domain.LedgerType;

public record LedgerEntryView(UUID id, LedgerType type, long amountCents, long balanceDeltaCents,
                              long reservedDeltaCents, UUID transactionId, Instant createdAt) {

    public static LedgerEntryView from(LedgerEntry e) {
        return new LedgerEntryView(e.getId(), e.getType(), e.getAmountCents(), e.getBalanceDeltaCents(),
                e.getReservedDeltaCents(), e.getTransactionId(), e.getCreatedAt());
    }
}
