package com.bankati.reconciliation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Justification obligatoire : on garde la trace de pourquoi un écart a été clos. */
public record ResolveRequest(@NotBlank @Size(max = 500) String note) {
}
