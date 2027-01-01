package com.bankati.reconciliation.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.bankati.reconciliation.config.ReconciliationProperties;
import com.bankati.reconciliation.repository.ClearingBatchRepository;

/**
 * Reprise après panne : retente les lots restés RECEIVED (service arrêté juste après la réception), FAILED (émetteur
 * indisponible) ou bloqués en RECONCILING. C'est ce qui rend le « mode panne » de la soutenance sans perte de fichier.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "reconciliation.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class ReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationJob.class);

    private final ClearingBatchRepository batches;
    private final ReconciliationService service;
    private final ReconciliationProperties props;
    private final Clock clock;

    public ReconciliationJob(ClearingBatchRepository batches, ReconciliationService service,
                             ReconciliationProperties props, Clock clock) {
        this.batches = batches;
        this.service = service;
        this.props = props;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${reconciliation.jobs.interval-ms:60000}")
    public void retryDueBatches() {
        runOnce();
    }

    /** Public pour être appelé directement par les tests. Renvoie le nombre de lots effectivement traités. */
    public int runOnce() {
        Instant now = clock.instant();
        List<UUID> due = batches.findDue(props.batch().maxAttempts(), now.minus(props.batch().retryDelay()),
                now.minus(props.batch().staleAfter()));
        int done = 0;
        for (UUID id : due) {
            try {
                if (service.reconcile(id, false)) {
                    done++;
                }
            } catch (RuntimeException e) {
                log.error("Reprise du lot {} impossible : {}", id, e.getClass().getSimpleName());
            }
        }
        return done;
    }
}
