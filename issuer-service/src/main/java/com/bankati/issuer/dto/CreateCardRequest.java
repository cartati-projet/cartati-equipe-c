package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.CardType;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Création d'une carte. Champs selon le type :
 * CLASSIC : accountId. PREPAID : holderId et initialTopUpCents (depuis le compte principal).
 * VIRTUAL : parentCardId, validUntil, maxAmountCents, singleUse.
 * Les plafonds sont facultatifs ; sinon les valeurs par défaut de la banque s'appliquent.
 */
public record CreateCardRequest(@NotNull CardType type,
                                UUID accountId,
                                UUID holderId,
                                @Min(0) Long initialTopUpCents,
                                UUID parentCardId,
                                Instant validUntil,
                                @Min(1) Long maxAmountCents,
                                Boolean singleUse,
                                @Min(1) Long perTxCents,
                                @Min(1) Long dailyCents,
                                @Min(1) Long monthlyCents) {
}
