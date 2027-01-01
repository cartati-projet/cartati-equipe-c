package com.bankati.issuer.dto;

import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record RefundRequest(@NotNull UUID refundId, @NotNull UUID transactionId, @NotNull @Min(1) Long amountCents) {
}
