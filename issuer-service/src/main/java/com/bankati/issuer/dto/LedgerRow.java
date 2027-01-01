package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.LedgerType;

/** Ligne lue par la requête du journal destiné à la réconciliation (jointure ledger, transaction, carte). */
public record LedgerRow(UUID transactionId, String authorizationCode, LedgerType type, long amountCents,
                        String currency, String bin, String last4, UUID merchantId, Instant occurredAt) {
}
