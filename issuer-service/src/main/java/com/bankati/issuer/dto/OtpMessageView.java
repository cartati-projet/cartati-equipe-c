package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.service.OtpOutbox;

/** Message de confirmation affiché au porteur (simule le SMS). Contient le code : ne jamais le journaliser. */
public record OtpMessageView(UUID transactionId, String cardMasked, long amountCents, String currency,
                             String code, Instant expiresAt) {

    public static OtpMessageView from(OtpOutbox.Message m) {
        return new OtpMessageView(m.transactionId(), m.cardMasked(), m.amountCents(), m.currency(), m.code(),
                m.expiresAt());
    }

    @Override
    public String toString() {
        return "OtpMessageView[transactionId=" + transactionId + ", code=***]";
    }
}
