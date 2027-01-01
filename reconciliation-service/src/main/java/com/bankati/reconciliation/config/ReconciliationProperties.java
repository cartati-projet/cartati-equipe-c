package com.bankati.reconciliation.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Réglages et secrets, lus depuis application.yml (les secrets viennent de variables d'environnement). */
@ConfigurationProperties(prefix = "reconciliation")
public record ReconciliationProperties(String internalToken, String issuerServiceUrl, Issuer issuer,
                                       Batch batch, Jobs jobs) {

    /** Lecture du journal de l'émetteur : contrat reconciliation-issuer (30 s, size <= 500). */
    public record Issuer(Duration connectTimeout, Duration readTimeout, int pageSize, int maxPages) {
    }

    /** Traitement asynchrone d'un lot et reprise après panne. */
    public record Batch(boolean async, int maxAttempts, Duration retryDelay, Duration staleAfter) {
    }

    public record Jobs(boolean enabled, long intervalMs) {
    }
}
