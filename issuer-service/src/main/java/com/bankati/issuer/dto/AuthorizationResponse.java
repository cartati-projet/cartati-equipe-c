package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.AuthStatus;
import com.bankati.issuer.domain.DeclineCode;
import com.bankati.issuer.domain.PaymentAuthorization;

import com.fasterxml.jackson.annotation.JsonInclude;

public record AuthorizationResponse(UUID transactionId, AuthStatus status,
                                    @JsonInclude(JsonInclude.Include.ALWAYS) DeclineCode declineCode,
                                    boolean otpRequired,
                                    @JsonInclude(JsonInclude.Include.ALWAYS) String authorizationCode,
                                    Instant processedAt) {

    public static AuthorizationResponse from(PaymentAuthorization p) {
        return new AuthorizationResponse(p.getTransactionId(), p.getStatus(), p.getDeclineCode(),
                p.getStatus() == AuthStatus.EN_ATTENTE, p.getAuthorizationCode(), p.getUpdatedAt());
    }
}
