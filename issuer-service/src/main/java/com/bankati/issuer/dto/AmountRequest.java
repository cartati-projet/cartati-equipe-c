package com.bankati.issuer.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Montant en centimes, entier strictement positif. */
public record AmountRequest(@NotNull @Min(1) Long amountCents) {
}
