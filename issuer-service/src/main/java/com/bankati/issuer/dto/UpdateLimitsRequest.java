package com.bankati.issuer.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Nouveaux plafonds courants. Le porteur ne peut pas dépasser les plafonds maximaux ; seuls
 * l'agent et l'administrateur peuvent fournir les champs « ceiling » pour changer ces maxima.
 */
public record UpdateLimitsRequest(@NotNull @Min(1) Long perTxCents,
                                  @NotNull @Min(1) Long dailyCents,
                                  @NotNull @Min(1) Long monthlyCents,
                                  @Min(1) Long perTxCeilingCents,
                                  @Min(1) Long dailyCeilingCents,
                                  @Min(1) Long monthlyCeilingCents) {
}
