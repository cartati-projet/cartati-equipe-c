package com.bankati.reconciliation.match;

import java.util.UUID;

import com.bankati.reconciliation.domain.DiscrepancyKind;
import com.bankati.reconciliation.domain.ItemType;

public record Finding(UUID transactionId, ItemType type, DiscrepancyKind kind, Long clearingAmountCents,
                      Long issuerAmountCents, String detail) {
}
