package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.AuthStatus;
import com.bankati.issuer.domain.LedgerType;
import com.fasterxml.jackson.annotation.JsonInclude;

/** Une ligne du journal destinée à la réconciliation (contrat reconciliation-issuer). Numéro de carte masqué. */
public record LedgerItem(UUID transactionId,
                         @JsonInclude(JsonInclude.Include.ALWAYS) String authorizationCode,
                         LedgerType type, long amountCents, String currency, String cardMasked, UUID merchantId,
                         AuthStatus status, Instant occurredAt) {

    public static LedgerItem from(LedgerRow r) {
        return new LedgerItem(r.transactionId(), r.authorizationCode(), r.type(), r.amountCents(), r.currency(),
                r.bin() + "******" + r.last4(), r.merchantId(),
                r.type() == LedgerType.CAPTURE ? AuthStatus.CAPTUREE : AuthStatus.REMBOURSEE, r.occurredAt());
    }
}
