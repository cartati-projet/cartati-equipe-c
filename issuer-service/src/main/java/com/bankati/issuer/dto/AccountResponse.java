package com.bankati.issuer.dto;

import java.util.UUID;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.AccountKind;

public record AccountResponse(UUID id, UUID holderId, AccountKind kind, String currency, long balanceCents,
                              long reservedCents, long availableCents) {

    public static AccountResponse from(Account a) {
        return new AccountResponse(a.getId(), a.getHolderId(), a.getKind(), a.getCurrency(), a.getBalanceCents(),
                a.getReservedCents(), a.available());
    }
}
