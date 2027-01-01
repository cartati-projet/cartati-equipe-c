package com.bankati.issuer.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import com.bankati.issuer.domain.AuthStatus;
import com.bankati.issuer.domain.Channel;
import com.bankati.issuer.dto.AuthorizationResponse;
import com.bankati.issuer.support.IssuerIT;

/** Tests pièges de la soutenance : opérations simultanées sur un solde qui n'en couvre qu'une. */
class ConcurrencyIT extends IssuerIT {

    private <T> List<T> runTogether(List<Callable<T>> jobs) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(jobs.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (Callable<T> job : jobs) {
            futures.add(pool.submit(() -> {
                start.await();
                return job.call();
            }));
        }
        start.countDown();
        List<T> results = new ArrayList<>();
        for (Future<T> f : futures) {
            results.add(f.get());
        }
        pool.shutdown();
        return results;
    }

    @Test
    void two_simultaneous_payments_on_a_balance_covering_one_authorize_only_one() throws Exception {
        Fixture f = fixture(100_00);
        List<Callable<AuthorizationResponse>> jobs = List.of(
                () -> authorizations.authorize(auth(UUID.randomUUID(), f.card(), 80_00, Channel.TERMINAL)),
                () -> authorizations.authorize(auth(UUID.randomUUID(), f.card(), 80_00, Channel.TERMINAL)));

        List<AuthorizationResponse> results = runTogether(jobs);

        long accepted = results.stream().filter(r -> r.status() == AuthStatus.AUTORISEE).count();
        assertThat(accepted).isEqualTo(1);
        assertThat(account(f.account().id()).getReservedCents()).isEqualTo(80_00);
        assertThat(ledger.integrity(f.account().id()).consistent()).isTrue();
    }

    @Test
    void same_transaction_sent_simultaneously_creates_one_hold() throws Exception {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();
        List<Callable<AuthorizationResponse>> jobs = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            jobs.add(() -> authorizations.authorize(auth(tx, f.card(), 30_00, Channel.TERMINAL)));
        }

        List<AuthorizationResponse> results = runTogether(jobs);

        assertThat(results).allMatch(r -> r.status() == AuthStatus.AUTORISEE);
        assertThat(results.stream().map(AuthorizationResponse::authorizationCode).distinct().count()).isEqualTo(1);
        assertThat(account(f.account().id()).getReservedCents()).isEqualTo(30_00);
    }

    @Test
    void double_capture_and_simultaneous_reversal_never_debit_twice() throws Exception {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();
        authorizations.authorize(auth(tx, f.card(), 50_00, Channel.TERMINAL));

        List<Callable<Object>> jobs = List.of(
                () -> operations.capture(tx, 50_00),
                () -> operations.capture(tx, 50_00),
                () -> {
                    try {
                        return operations.reverse(tx);
                    } catch (RuntimeException e) {
                        return e;
                    }
                });
        try {
            runTogether(jobs);
        } catch (Exception ignored) {
            // une capture peut échouer si l'annulation a gagné : seul compte l'état final
        }

        var a = account(f.account().id());
        assertThat(a.getReservedCents()).isZero();
        assertThat(a.getBalanceCents()).isIn(100_00L, 50_00L); // jamais 0 : pas de double débit
        assertThat(ledger.integrity(f.account().id()).consistent()).isTrue();
    }
}
