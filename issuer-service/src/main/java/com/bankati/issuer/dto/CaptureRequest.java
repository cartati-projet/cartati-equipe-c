package com.bankati.issuer.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CaptureRequest(@NotNull @Min(1) Long amountCents) {
}
