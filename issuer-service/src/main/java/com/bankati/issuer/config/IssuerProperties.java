package com.bankati.issuer.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Réglages métier et secrets, lus depuis application.yml (les secrets viennent de variables d'environnement). */
@ConfigurationProperties(prefix = "issuer")
public record IssuerProperties(String internalToken, String userServiceUrl, String switchServiceUrl, Card card, Authorization authorization,
                               Otp otp, Jobs jobs, Seed seed) {

    public record Card(String bin, int validityYears, long defaultPerTxCents, long defaultDailyCents,
                       long defaultMonthlyCents, String encryptionKey, String hmacKey) {
    }

    public record Authorization(Duration holdTtl) {
    }

    public record Otp(Duration validity) {
    }

    public record Jobs(boolean enabled, long intervalMs) {
    }

    public record Seed(boolean enabled, String clientUserId) {
    }
}
