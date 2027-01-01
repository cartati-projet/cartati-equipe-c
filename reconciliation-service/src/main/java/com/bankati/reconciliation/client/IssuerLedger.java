package com.bankati.reconciliation.client;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.bankati.reconciliation.domain.ItemType;

/** Journal d'un jour comptable de l'émetteur, relu en entier (contrat reconciliation-issuer). */
public record IssuerLedger(LocalDate businessDate, long captureTotalCents, long refundTotalCents,
                           List<Item> items) {

    public record Item(UUID transactionId, String authorizationCode, ItemType type, long amountCents, String currency,
                       String cardMasked, UUID merchantId, String status, Instant occurredAt) {
    }
}
