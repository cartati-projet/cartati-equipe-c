package com.bankati.issuer.support;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.bankati.issuer.dto.UserInfo;
import com.bankati.issuer.service.UserDirectory;
import com.bankati.issuer.service.WalletTokenizer;

/** Beans de test : horloge contrôlable et faux annuaire d'utilisateurs (pas de vrai user-service). */
@TestConfiguration
public class TestBeans {

    public static final Instant BASE_TIME = Instant.parse("2026-12-22T10:00:00Z");

    @Bean
    @Primary
    public TestClock testClock() {
        return new TestClock(BASE_TIME);
    }

    @Bean
    @Primary
    public StubUserDirectory stubUserDirectory() {
        return new StubUserDirectory();
    }

    @Bean
    @Primary
    public StubWalletTokenizer stubWalletTokenizer() {
        return new StubWalletTokenizer();
    }

    /** Faux coffre de jetons : retient ce qu'on lui confie, sans appeler le vrai switch. */
    public static class StubWalletTokenizer implements WalletTokenizer {

        public final Map<UUID, String> issued = new HashMap<>();
        public final java.util.List<UUID> revoked = new java.util.ArrayList<>();
        public boolean down;
        public String lastPan;

        @Override
        public String enroll(UUID cardId, String pan, int expiryMonth, int expiryYear) {
            if (down) {
                throw com.bankati.issuer.exception.Errors.serviceUnavailable("switch arrêté");
            }
            lastPan = pan;
            String token = "wt_test_" + UUID.randomUUID();
            issued.put(cardId, token);
            return token;
        }

        @Override
        public void revoke(UUID cardId) {
            revoked.add(cardId);
            issued.remove(cardId);
        }
    }

    public static class StubUserDirectory implements UserDirectory {

        private final Map<UUID, UserInfo> users = new HashMap<>();

        public void add(UserInfo info) {
            users.put(info.id(), info);
        }

        @Override
        public Optional<UserInfo> find(UUID userId) {
            return Optional.ofNullable(users.get(userId));
        }
    }
}
