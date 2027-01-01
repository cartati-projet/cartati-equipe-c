package com.bankati.issuer.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Implémentation en mémoire : suffisante pour la simulation (les messages sont perdus au redémarrage,
 * et ne sont pas partagés entre plusieurs instances du service).
 */
@Component
public class InMemoryOtpOutbox implements OtpOutbox {

    private final Map<UUID, Message> messages = new ConcurrentHashMap<>();

    @Override
    public void publish(Message message) {
        messages.put(message.transactionId(), message);
    }

    @Override
    public List<Message> pendingFor(UUID holderId, Instant now) {
        messages.values().removeIf(m -> !now.isBefore(m.expiresAt()));
        return messages.values().stream()
                .filter(m -> m.holderId().equals(holderId))
                .sorted((a, b) -> b.expiresAt().compareTo(a.expiresAt()))
                .toList();
    }

    @Override
    public void remove(UUID transactionId) {
        messages.remove(transactionId);
    }
}
