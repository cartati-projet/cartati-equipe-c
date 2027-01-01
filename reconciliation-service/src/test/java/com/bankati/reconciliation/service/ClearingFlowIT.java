package com.bankati.reconciliation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.bankati.reconciliation.config.ReconciliationProperties;
import com.bankati.reconciliation.domain.BatchStatus;
import com.bankati.reconciliation.domain.Discrepancy;
import com.bankati.reconciliation.domain.DiscrepancyKind;
import com.bankati.reconciliation.domain.DiscrepancyStatus;
import com.bankati.reconciliation.exception.ApiException;
import com.bankati.reconciliation.support.ClearingFixtures;
import com.bankati.reconciliation.support.ClearingFixtures.Row;
import com.bankati.reconciliation.support.ReconciliationIT;

/** Parcours de bout en bout : réception du fichier, comparaison, écarts, panne de l'émetteur, reprise. */
class ClearingFlowIT extends ReconciliationIT {

    @Autowired
    private ReconciliationProperties props;

    private static String code(Throwable t) {
        return ((ApiException) t).getCode();
    }

    @Test
    void matching_day_is_reconciled_without_any_discrepancy() {
        Row a = Row.capture(12_500);
        Row b = Row.capture(4_000);
        Row refund = Row.refundOf(a, 2_000);
        issuerHas(a, b, refund);

        UUID batchId = send(List.of(a, b, refund));

        assertThat(batches.findById(batchId).orElseThrow().getStatus()).isEqualTo(BatchStatus.RECONCILED);
        assertThat(discrepancies.findByBatchId(batchId)).isEmpty();
        var run = runs.findByBatchIdOrderByFinishedAtDesc(batchId).get(0);
        assertThat(run.getMatchedCount()).isEqualTo(3);
        assertThat(run.getClearingCaptureCents()).isEqualTo(run.getIssuerCaptureCents()).isEqualTo(16_500);
        assertThat(run.getClearingRefundCents()).isEqualTo(run.getIssuerRefundCents()).isEqualTo(2_000);
    }

    @Test
    void scenario_transaction_missing_on_one_side_is_recorded_on_the_right_side() {
        Row both = Row.capture(10_000);
        Row onlySwitch = Row.capture(7_000);   // le switch l'a compensée, la banque ne l'a jamais enregistrée
        Row onlyBank = Row.capture(3_000);     // la banque a débité, le switch ne l'a pas compensée
        issuerHas(both, onlyBank);

        UUID batchId = send(List.of(both, onlySwitch));

        assertThat(kinds(batchId, DiscrepancyKind.MISSING_AT_ISSUER)).singleElement()
                .satisfies(d -> assertThat(d.getTransactionId()).isEqualTo(onlySwitch.tx()));
        assertThat(kinds(batchId, DiscrepancyKind.MISSING_IN_CLEARING)).singleElement()
                .satisfies(d -> assertThat(d.getTransactionId()).isEqualTo(onlyBank.tx()));
        assertThat(discrepancies.findByBatchId(batchId)).hasSize(2).allMatch(d -> d.getStatus() == DiscrepancyStatus.OPEN);
        var run = runs.findByBatchIdOrderByFinishedAtDesc(batchId).get(0);
        assertThat(run.getIssuerCaptureCents() - run.getClearingCaptureCents()).isEqualTo(3_000 - 7_000);
    }

    @Test
    void same_file_sent_twice_is_not_processed_twice() {
        Row a = Row.capture(5_000);
        issuerHas(a);
        byte[] content = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(a)));
        UUID batchId = UUID.randomUUID();
        String metadata = ClearingFixtures.metadata(batchId, day, List.of(a), content);

        var first = files.receive(metadata, content);
        var second = files.receive(metadata, content);

        assertThat(first.created()).isTrue();
        assertThat(second.created()).isFalse();
        assertThat(second.receipt().batchId()).isEqualTo(batchId);
        assertThat(runs.findByBatchIdOrderByFinishedAtDesc(batchId)).hasSize(1);
        assertThat(issuer.calls()).isEqualTo(1);
    }

    @Test
    void same_batch_id_with_a_different_file_is_a_conflict() {
        Row a = Row.capture(5_000);
        Row b = Row.capture(6_000);
        UUID batchId = UUID.randomUUID();
        byte[] first = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(a)));
        byte[] second = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(a, b)));
        files.receive(ClearingFixtures.metadata(batchId, day, List.of(a), first), first);

        assertThatThrownBy(() -> files.receive(ClearingFixtures.metadata(batchId, day, List.of(a, b), second), second))
                .isInstanceOf(ApiException.class).satisfies(e -> assertThat(code(e)).isEqualTo("BATCH_CONFLICT"));
    }

    @Test
    void corrupted_file_is_rejected_and_nothing_is_stored() {
        Row a = Row.capture(5_000);
        byte[] content = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(a)));
        UUID batchId = UUID.randomUUID();
        String metadata = ClearingFixtures.metadata(batchId, day, List.of(a), content);
        byte[] tampered = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(a.withAmount(5_001))));

        assertThatThrownBy(() -> files.receive(metadata, tampered))
                .isInstanceOf(ApiException.class).satisfies(e -> assertThat(code(e)).isEqualTo("CHECKSUM_MISMATCH"));
        assertThat(batches.findById(batchId)).isEmpty();
    }

    @Test
    void metadata_that_disagrees_with_the_file_is_rejected() {
        Row a = Row.capture(5_000);
        byte[] content = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(a)));
        UUID batchId = UUID.randomUUID();
        String wrongTotal = ClearingFixtures.metadata(batchId, day, List.of(a.withAmount(9_999)), content);

        assertThatThrownBy(() -> files.receive(wrongTotal, content))
                .isInstanceOf(ApiException.class).satisfies(e -> assertThat(code(e)).isEqualTo("VALIDATION_ERROR"));
        assertThat(batches.findById(batchId)).isEmpty();
    }

    @Test
    void file_with_a_full_card_number_is_refused() {
        Row leaked = new Row(UUID.randomUUID(), com.bankati.reconciliation.domain.ItemType.CAPTURE, 100, "MAD",
                "4111111111111111", ClearingFixtures.MERCHANT, "AUTH1");
        byte[] content = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(leaked)));
        UUID batchId = UUID.randomUUID();

        assertThatThrownBy(() -> files.receive(ClearingFixtures.metadata(batchId, day, List.of(leaked), content), content))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> {
                    assertThat(code(e)).isEqualTo("VALIDATION_ERROR");
                    assertThat(e.getMessage()).doesNotContain("4111111111111111");
                });
        assertThat(batches.findById(batchId)).isEmpty();
    }

    @Test
    void issuer_outage_keeps_the_batch_failed_then_the_retry_job_finishes_it() {
        Row a = Row.capture(8_000);
        issuerHas(a);
        issuer.setDown(true);

        UUID batchId = send(List.of(a));

        var failed = batches.findById(batchId).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(failed.getAttempts()).isEqualTo(1);
        assertThat(failed.getFailureReason()).isNotBlank();
        assertThat(runs.findByBatchIdOrderByFinishedAtDesc(batchId)).isEmpty();

        ReconciliationJob job = new ReconciliationJob(batches, reconciliation, props, clock);
        assertThat(job.runOnce()).isZero(); // trop tôt : le délai avant nouvel essai n'est pas écoulé
        issuer.setDown(false);
        assertThat(job.runOnce()).isZero();

        clock.advance(props.batch().retryDelay().plusSeconds(1));
        assertThat(job.runOnce()).isEqualTo(1);
        var done = batches.findById(batchId).orElseThrow();
        assertThat(done.getStatus()).isEqualTo(BatchStatus.RECONCILED);
        assertThat(done.getAttempts()).isEqualTo(2);
        assertThat(discrepancies.findByBatchId(batchId)).isEmpty();
    }

    @Test
    void a_batch_stuck_in_progress_is_taken_over_after_the_stale_delay() {
        Row a = Row.capture(8_000);
        issuerHas(a);
        issuer.setDown(true);
        UUID batchId = send(List.of(a));
        issuer.setDown(false);
        // Simule un service arrêté en pleine comparaison : le lot est resté « en cours ».
        batches.claim(batchId, java.util.EnumSet.of(BatchStatus.FAILED), clock.instant(), clock.instant().minus(Duration.ofDays(1)));
        assertThat(batches.findById(batchId).orElseThrow().getStatus()).isEqualTo(BatchStatus.RECONCILING);

        assertThat(reconciliation.reconcile(batchId, false)).isFalse(); // encore récent : un autre traitement l'a peut-être

        clock.advance(props.batch().staleAfter().plusSeconds(1));
        assertThat(reconciliation.reconcile(batchId, false)).isTrue();
        assertThat(batches.findById(batchId).orElseThrow().getStatus()).isEqualTo(BatchStatus.RECONCILED);
    }

    @Test
    void rerun_clears_a_discrepancy_that_disappeared_but_never_reopens_a_resolved_one() {
        Row late = Row.capture(7_000);
        Row wrongAmount = Row.capture(2_000);
        issuerHas(wrongAmount.withAmount(1_500));
        UUID batchId = send(List.of(late, wrongAmount));

        Discrepancy missing = kinds(batchId, DiscrepancyKind.MISSING_AT_ISSUER).get(0);
        Discrepancy mismatch = kinds(batchId, DiscrepancyKind.AMOUNT_MISMATCH).get(0);
        // Un agent clôt l'écart de montant avec une justification.
        mismatch.resolve(UUID.randomUUID(), "Montant corrigé par avoir", clock.instant());
        discrepancies.save(mismatch);

        // L'émetteur enregistre enfin l'écriture tardive : l'écart « manquant » doit disparaître à la relance.
        issuerHas(late);
        assertThat(reconciliation.reconcile(batchId, true)).isTrue();

        assertThat(discrepancies.findById(missing.getId()).orElseThrow().getStatus()).isEqualTo(DiscrepancyStatus.AUTO_CLEARED);
        var stillResolved = discrepancies.findById(mismatch.getId()).orElseThrow();
        assertThat(stillResolved.getStatus()).isEqualTo(DiscrepancyStatus.RESOLVED);
        assertThat(stillResolved.getResolutionNote()).isEqualTo("Montant corrigé par avoir");
        assertThat(discrepancies.findByBatchId(batchId)).hasSize(2); // aucun doublon créé par la relance
        assertThat(runs.findByBatchIdOrderByFinishedAtDesc(batchId)).hasSize(2);
    }

    @Test
    void the_same_discrepancy_is_not_duplicated_by_a_rerun() {
        Row onlySwitch = Row.capture(7_000);
        UUID batchId = send(List.of(onlySwitch));
        reconciliation.reconcile(batchId, true);
        reconciliation.reconcile(batchId, true);
        assertThat(discrepancies.findByBatchId(batchId)).hasSize(1);
    }

    @Test
    void a_simultaneous_send_of_the_same_file_creates_one_batch_and_one_comparison() throws Exception {
        Row a = Row.capture(5_000);
        issuerHas(a);
        byte[] content = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(a)));
        UUID batchId = UUID.randomUUID();
        String metadata = ClearingFixtures.metadata(batchId, day, List.of(a), content);

        ExecutorService pool = Executors.newFixedThreadPool(5);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ClearingFileService.Result>> results = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Callable<ClearingFileService.Result> job = () -> {
                start.await();
                return files.receive(metadata, content);
            };
            results.add(pool.submit(job));
        }
        start.countDown();
        int created = 0;
        for (Future<ClearingFileService.Result> f : results) {
            if (f.get().created()) {
                created++;
            }
        }
        pool.shutdown();

        assertThat(created).isEqualTo(1);
        assertThat(batches.findById(batchId)).isPresent();
        assertThat(runs.findByBatchIdOrderByFinishedAtDesc(batchId)).hasSize(1);
    }
}
