package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardLimit;
import com.bankati.issuer.domain.CardStatus;
import com.bankati.issuer.domain.CardType;

/** Vue d'une carte : le numéro est toujours masqué (6 premiers et 4 derniers chiffres). */
public record CardResponse(UUID id, CardType type, CardStatus status, String maskedNumber, int expiryMonth,
                           int expiryYear, Instant validUntil, UUID holderId, UUID accountId, UUID parentCardId,
                           boolean singleUse, Long maxAmountCents, LimitsView limits, boolean walletActive) {

    public static CardResponse from(Card c, CardLimit limit, boolean walletActive) {
        return new CardResponse(c.getId(), c.getType(), c.getStatus(), c.maskedNumber(), c.getExpiryMonth(),
                c.getExpiryYear(), c.getValidUntil(), c.getHolderId(), c.getAccountId(), c.getParentCardId(),
                c.isSingleUse(), c.getMaxAmountCents(), limit == null ? null : LimitsView.from(limit), walletActive);
    }
}
