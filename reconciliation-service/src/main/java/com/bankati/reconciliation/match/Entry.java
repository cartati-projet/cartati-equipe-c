package com.bankati.reconciliation.match;

import java.util.UUID;

import com.bankati.reconciliation.domain.ItemType;

/** Une opération vue d'un côté (fichier du switch ou journal de l'émetteur), sous une forme commune. */
public record Entry(UUID transactionId, ItemType type, long amountCents, String currency, String cardMasked,
                    UUID merchantId, String authorizationCode) {
}
