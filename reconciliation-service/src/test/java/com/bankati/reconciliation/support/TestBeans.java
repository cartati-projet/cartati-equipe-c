package com.bankati.reconciliation.support;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.bankati.reconciliation.client.IssuerLedger;
import com.bankati.reconciliation.client.IssuerLedgerClient;
import com.bankati.reconciliation.client.IssuerUnavailableException;
import com.bankati.reconciliation.domain.ItemType;

/** Beans de test : horloge contrôlable et faux journal de l'émetteur (pas de vrai issuer-service). */
@TestConfiguration
public class TestBeans {

    public static final Instant BASE_TIME = Instant.parse("2026-12-15T00:10:00Z");

    @Bean
    @Primary
    public TestClock testClock() {
        return new TestClock(BASE_TIME);
    }

    @Bean
    @Primary
    public StubIssuerLedger stubIssuerLedger() {
        return new StubIssuerLedger();
    }

    public static class StubIssuerLedger implements IssuerLedgerClient {

        private final Map<LocalDate, List<IssuerLedger.Item>> days = new ConcurrentHashMap<>();
        private volatile boolean down;
        private volatile int calls;

        public void setDay(LocalDate date, List<IssuerLedger.Item> items) {
            days.put(date, new ArrayList<>(items));
        }

        public void add(LocalDate date, IssuerLedger.Item item) {
            days.computeIfAbsent(date, d -> new ArrayList<>()).add(item);
        }

        public void setDown(boolean down) {
            this.down = down;
        }

        public int calls() {
            return calls;
        }

        @Override
        public IssuerLedger fetchDay(LocalDate businessDate) {
            calls++;
            if (down) {
                throw new IssuerUnavailableException("Journal de l'émetteur indisponible : simulation de panne");
            }
            List<IssuerLedger.Item> items = List.copyOf(days.getOrDefault(businessDate, List.of()));
            long captures = items.stream().filter(i -> i.type() == ItemType.CAPTURE).mapToLong(IssuerLedger.Item::amountCents).sum();
            long refunds = items.stream().filter(i -> i.type() == ItemType.REFUND).mapToLong(IssuerLedger.Item::amountCents).sum();
            return new IssuerLedger(businessDate, captures, refunds, items);
        }
    }
}
