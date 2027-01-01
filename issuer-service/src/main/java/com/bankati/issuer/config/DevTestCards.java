package com.bankati.issuer.config;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Cartes de test créées par DevDataLoader, gardées en mémoire seulement (jamais dans les logs ni en base). */
@Component
@ConditionalOnProperty(prefix = "issuer.seed", name = "enabled", havingValue = "true")
public class DevTestCards {

    private final AtomicReference<List<Entry>> entries = new AtomicReference<>(List.of());

    public void set(List<Entry> list) {
        entries.set(List.copyOf(list));
    }

    public List<Entry> all() {
        return entries.get();
    }

    public record Entry(String label, String number, int expiryMonth, int expiryYear, String cvv, String hint) {

        @Override
        public String toString() {
            return "Entry[label=" + label + ", number=***, cvv=***]";
        }
    }
}
