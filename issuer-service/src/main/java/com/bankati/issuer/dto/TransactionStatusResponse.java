package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.AuthStatus;
import com.bankati.issuer.domain.PaymentAuthorization;

public record TransactionStatusResponse(UUID transactionId, AuthStatus status, Instant updatedAt) {

    public static TransactionStatusResponse from(PaymentAuthorization p) {
        return new TransactionStatusResponse(p.getTransactionId(), p.getStatus(), p.getUpdatedAt());
    }
}
