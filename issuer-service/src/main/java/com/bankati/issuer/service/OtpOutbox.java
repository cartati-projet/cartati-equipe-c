package com.bankati.issuer.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Canal simulé d'envoi du code OTP au porteur (équivalent d'un SMS).
 * Le code n'est jamais écrit dans les logs : il est lu par l'application du porteur
 * (GET /api/issuer/me/otp-messages), comme le porteur lirait son SMS.
 */
public interface OtpOutbox {

    void publish(Message message);

    /** Messages encore valables pour ce porteur. */
    List<Message> pendingFor(UUID holderId, Instant now);

    void remove(UUID transactionId);

    record Message(UUID transactionId, UUID holderId, String cardMasked, long amountCents, String currency,
                   String code, Instant expiresAt) {
    }
}
