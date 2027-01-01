package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.Channel;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Demande d'autorisation du switch (contrat switch-issuer.openapi.yaml). */
public record AuthorizationRequest(@NotNull UUID transactionId,
                                   @NotNull UUID merchantId,
                                   @Pattern(regexp = "^[A-Z]{2}$") String merchantCountry,
                                   @NotNull @Min(1) Long amountCents,
                                   @NotNull @Pattern(regexp = "^[A-Z]{3}$") String currency,
                                   @NotNull Channel channel,
                                   @NotNull @Valid CardData card,
                                   @NotNull Instant requestedAt) {

    /** Le CVV est facultatif pour le canal WALLET uniquement (voir AuthorizationService). */
    /** Données sensibles : le numéro et le CVV n'apparaissent jamais dans toString(), donc jamais dans un log. */
    public record CardData(@NotNull @Pattern(regexp = "^[0-9]{16}$") String number,
                           @NotNull @Min(1) @Max(12) Integer expiryMonth,
                           @NotNull @Min(2000) @Max(2099) Integer expiryYear,
                           @Pattern(regexp = "^[0-9]{3}$") String cvv) {

        @Override
        public String toString() {
            return "CardData[number=" + number.substring(0, 6) + "******" + number.substring(12) + ", cvv=***]";
        }
    }
}
