package com.bankati.reconciliation.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Métadonnées du lot (contrat clearing-reconciliation). Montants en centimes, entiers. */
public record ClearingFileMetadata(@NotNull UUID batchId,
                                   @NotNull LocalDate businessDate,
                                   @NotNull @Min(0) Integer itemCount,
                                   @NotNull @Min(0) Long captureTotalCents,
                                   @NotNull @Min(0) Long refundTotalCents,
                                   @NotNull @Pattern(regexp = "^[a-f0-9]{64}$") String sha256,
                                   @NotNull Instant generatedAt) {
}
