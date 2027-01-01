package com.bankati.reconciliation.support;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import com.bankati.reconciliation.client.IssuerLedger;
import com.bankati.reconciliation.domain.ItemType;

/** Fabrique de fichiers de compensation et d'écritures de l'émetteur pour les tests. */
public final class ClearingFixtures {

    public static final UUID MERCHANT = UUID.fromString("9c1d5e7a-2b3f-4a68-b0d1-7e4f5a6b8c90");
    public static final String CARD = "411111******1111";

    private ClearingFixtures() {
    }

    public record Row(UUID tx, ItemType type, long amount, String currency, String card, UUID merchant, String auth) {
        public static Row capture(long amount) {
            return new Row(UUID.randomUUID(), ItemType.CAPTURE, amount, "MAD", CARD, MERCHANT, "AUTH" + (int) (Math.random() * 90000 + 10000));
        }

        public static Row refundOf(Row capture, long amount) {
            return new Row(capture.tx(), ItemType.REFUND, amount, "MAD", CARD, MERCHANT, capture.auth());
        }

        public Row withAmount(long newAmount) {
            return new Row(tx, type, newAmount, currency, card, merchant, auth);
        }

        public IssuerLedger.Item asIssuerItem() {
            return new IssuerLedger.Item(tx, auth, type, amount, currency, card, merchant,
                    type == ItemType.CAPTURE ? "CAPTUREE" : "REMBOURSEE", Instant.parse("2026-12-14T09:30:17Z"));
        }
    }

    public static String csv(List<Row> rows) {
        String header = "transactionId,authorizationCode,type,amountCents,currency,cardMasked,merchantId,status,occurredAt\n";
        return header + rows.stream().map(r -> String.join(",", r.tx().toString(), r.auth() == null ? "" : r.auth(),
                r.type().name(), Long.toString(r.amount()), r.currency(), r.card(), r.merchant().toString(),
                r.type() == ItemType.CAPTURE ? "CAPTUREE" : "REMBOURSEE", "2026-12-14T09:30:17Z"))
                .collect(Collectors.joining("\n", "", rows.isEmpty() ? "" : "\n"));
    }

    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String metadata(UUID batchId, LocalDate date, List<Row> rows, byte[] content) {
        long captures = rows.stream().filter(r -> r.type() == ItemType.CAPTURE).mapToLong(Row::amount).sum();
        long refunds = rows.stream().filter(r -> r.type() == ItemType.REFUND).mapToLong(Row::amount).sum();
        return """
                {"batchId":"%s","businessDate":"%s","itemCount":%d,"captureTotalCents":%d,"refundTotalCents":%d,
                 "sha256":"%s","generatedAt":"2026-12-14T23:59:30Z"}
                """.formatted(batchId, date, rows.size(), captures, refunds, sha256(content));
    }

    public static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
