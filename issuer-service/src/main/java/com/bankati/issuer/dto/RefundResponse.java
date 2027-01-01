package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.AuthStatus;

public record RefundResponse(UUID refundId, UUID transactionId, AuthStatus status, long refundedCents,
                             long remainingCents, Instant processedAt) {
}
