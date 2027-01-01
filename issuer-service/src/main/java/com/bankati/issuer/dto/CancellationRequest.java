package com.bankati.issuer.dto;

import jakarta.validation.constraints.NotNull;

public record CancellationRequest(@NotNull CancellationReason reason) {
}
