package com.bankati.reconciliation.match;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.bankati.reconciliation.domain.DiscrepancyKind;
import com.bankati.reconciliation.domain.ItemType;

class ReconcilerTest {

    private static final UUID MERCHANT = UUID.randomUUID();

    private static Entry capture(UUID tx, long amount) {
        return new Entry(tx, ItemType.CAPTURE, amount, "MAD", "411111******1111", MERCHANT, "AUTH01");
    }

    private static Entry refund(UUID tx, long amount) {
        return new Entry(tx, ItemType.REFUND, amount, "MAD", "411111******1111", MERCHANT, "AUTH01");
    }

    @Test
    void identical_sides_have_no_discrepancy() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        MatchResult r = Reconciler.compare(List.of(capture(a, 100), capture(b, 250)), List.of(capture(b, 250), capture(a, 100)));
        assertThat(r.findings()).isEmpty();
        assertThat(r.matchedKeys()).isEqualTo(2);
    }

    @Test
    void transaction_missing_at_the_issuer() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        MatchResult r = Reconciler.compare(List.of(capture(a, 100), capture(b, 250)), List.of(capture(a, 100)));
        assertThat(r.findings()).singleElement().satisfies(f -> {
            assertThat(f.kind()).isEqualTo(DiscrepancyKind.MISSING_AT_ISSUER);
            assertThat(f.transactionId()).isEqualTo(b);
            assertThat(f.clearingAmountCents()).isEqualTo(250);
            assertThat(f.issuerAmountCents()).isNull();
        });
    }

    @Test
    void transaction_missing_in_the_clearing_file() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        MatchResult r = Reconciler.compare(List.of(capture(a, 100)), List.of(capture(a, 100), capture(b, 250)));
        assertThat(r.findings()).singleElement().satisfies(f -> {
            assertThat(f.kind()).isEqualTo(DiscrepancyKind.MISSING_IN_CLEARING);
            assertThat(f.transactionId()).isEqualTo(b);
            assertThat(f.issuerAmountCents()).isEqualTo(250);
        });
    }

    @Test
    void different_amounts_are_reported_with_both_values() {
        UUID a = UUID.randomUUID();
        MatchResult r = Reconciler.compare(List.of(capture(a, 100)), List.of(capture(a, 90)));
        assertThat(r.findings()).singleElement().satisfies(f -> {
            assertThat(f.kind()).isEqualTo(DiscrepancyKind.AMOUNT_MISMATCH);
            assertThat(f.clearingAmountCents()).isEqualTo(100);
            assertThat(f.issuerAmountCents()).isEqualTo(90);
        });
        assertThat(r.matchedKeys()).isZero();
    }

    @Test
    void partial_refunds_are_compared_by_their_sum() {
        UUID a = UUID.randomUUID();
        // Le switch compense deux remboursements partiels de 30 et 20 ; l'émetteur a les mêmes (ou un total égal).
        MatchResult r = Reconciler.compare(
                List.of(capture(a, 100), refund(a, 30), refund(a, 20)),
                List.of(capture(a, 100), refund(a, 30), refund(a, 20)));
        assertThat(r.findings()).isEmpty();
        MatchResult sameTotal = Reconciler.compare(
                List.of(capture(a, 100), refund(a, 30), refund(a, 20)),
                List.of(capture(a, 100), refund(a, 50)));
        assertThat(sameTotal.findings()).isEmpty();
        MatchResult different = Reconciler.compare(
                List.of(capture(a, 100), refund(a, 30), refund(a, 20)),
                List.of(capture(a, 100), refund(a, 30)));
        assertThat(different.findings()).singleElement().satisfies(f -> {
            assertThat(f.kind()).isEqualTo(DiscrepancyKind.AMOUNT_MISMATCH);
            assertThat(f.type()).isEqualTo(ItemType.REFUND);
        });
    }

    @Test
    void a_capture_listed_twice_is_a_duplicate_never_a_normal_case() {
        UUID a = UUID.randomUUID();
        MatchResult r = Reconciler.compare(List.of(capture(a, 100), capture(a, 100)), List.of(capture(a, 100)));
        assertThat(r.findings()).extracting(Finding::kind).containsExactly(DiscrepancyKind.DUPLICATE_IN_CLEARING);
        MatchResult atIssuer = Reconciler.compare(List.of(capture(a, 100)), List.of(capture(a, 100), capture(a, 100)));
        assertThat(atIssuer.findings()).extracting(Finding::kind).containsExactly(DiscrepancyKind.DUPLICATE_AT_ISSUER);
    }

    @Test
    void same_amount_but_other_merchant_or_currency_is_an_attribute_mismatch() {
        UUID a = UUID.randomUUID();
        Entry left = capture(a, 100);
        Entry right = new Entry(a, ItemType.CAPTURE, 100, "EUR", "411111******1111", UUID.randomUUID(), "AUTH01");
        MatchResult r = Reconciler.compare(List.of(left), List.of(right));
        assertThat(r.findings()).singleElement().satisfies(f -> {
            assertThat(f.kind()).isEqualTo(DiscrepancyKind.ATTRIBUTE_MISMATCH);
            assertThat(f.detail()).contains("currency").contains("merchantId").doesNotContain("411111");
        });
    }

    @Test
    void capture_and_refund_of_the_same_transaction_are_independent_keys() {
        UUID a = UUID.randomUUID();
        MatchResult r = Reconciler.compare(List.of(capture(a, 100), refund(a, 40)), List.of(capture(a, 100)));
        assertThat(r.findings()).singleElement().satisfies(f -> {
            assertThat(f.kind()).isEqualTo(DiscrepancyKind.MISSING_AT_ISSUER);
            assertThat(f.type()).isEqualTo(ItemType.REFUND);
        });
    }

    @Test
    void empty_days_match() {
        assertThat(Reconciler.compare(List.of(), List.of()).findings()).isEmpty();
    }
}
