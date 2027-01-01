package com.bankati.issuer.dto;

import java.util.UUID;

/** Contrôle « solde = somme du journal » pour un compte. */
public record IntegrityResponse(UUID accountId, long balanceCents, long ledgerBalanceCents, long reservedCents,
                                long ledgerReservedCents, boolean consistent) {
}
