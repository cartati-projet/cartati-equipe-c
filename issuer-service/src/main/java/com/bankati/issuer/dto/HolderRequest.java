package com.bankati.issuer.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record HolderRequest(@NotNull UUID userId, @NotBlank @Size(max = 200) String fullName) {
}
