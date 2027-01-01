package com.bankati.issuer.dto;

import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record CreateAccountRequest(@NotNull UUID holderId,
                                   @Pattern(regexp = "^[A-Z]{3}$") String currency,
                                   @Min(0) Long initialDepositCents) {
}
