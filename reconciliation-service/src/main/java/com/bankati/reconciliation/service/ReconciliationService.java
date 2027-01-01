package com.bankati.reconciliation.service;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.bankati.reconciliation.client.IssuerLedger;
import com.bankati.reconciliation.client.IssuerLedgerClient;
import com.bankati.reconciliation.client.IssuerUnavailableException;
import com.bankati.reconciliation.config.ReconciliationProperties;
import com.bankati.reconciliation.domain.BatchStatus;
import com.bankati.reconciliation.domain.ClearingBatch;
import com.bankati.reconciliation.domain.ClearingItem;
import com.bankati.reconciliation.domain.Discrepancy;
import com.bankati.reconciliation.domain.DiscrepancyStatus;
import com.bankati.reconciliation.domain.ItemType;
import com.bankati.reconciliation.domain.ReconciliationRun;
import com.bankati.reconciliation.match.Entry;
import com.bankati.reconciliation.match.Finding;
import com.bankati.reconciliation.match.MatchResult;
import com.bankati.reconciliation.match.Reconciler;
import com.bankati.reconciliation.repository.ClearingBatchRepository;
import com.bankati.reconciliation.repository.ClearingItemRepository;
import com.bankati.reconciliation.repository.DiscrepancyRepository;
import com.bankati.reconciliation.repository.ReconciliationRunRepository;

/**
 * Batch de réconciliation. Étapes : prendre le lot (verrou atomique) ; relire le fichier en base ; lire le journal
 * de l'émetteur par son API (HORS transaction : un appel réseau lent ne doit pas garder une transaction ouverte) ;
 * comparer ; enregistrer le résultat d'un seul bloc. Si l'émetteur est en panne, le lot passe en FAILED et le job
 * de reprise le retente : rien n'est perdu et un lot n'est jamais marqué RECONCILED sans avoir été comparé.
 */
@Service
public class ReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

    private final ClearingBatchRepository batches;
    private final ClearingItemRepository items;
    private final ReconciliationRunRepository runs;
    private final DiscrepancyRepository discrepancies;
    private final IssuerLedgerClient issuer;
    private final ReconciliationProperties props;
    private final Executor executor;
    private final TransactionTemplate tx;
    private final Clock clock;

    public ReconciliationService(ClearingBatchRepository batches, ClearingItemRepository items,
                                 ReconciliationRunRepository runs, DiscrepancyRepository discrepancies,
                                 IssuerLedgerClient issuer, ReconciliationProperties props,
                                 @Qualifier("reconciliationExecutor") Executor executor,
                                 PlatformTransactionManager txManager, Clock clock) {
        this.batches = batches;
        this.items = items;
        this.runs = runs;
        this.discrepancies = discrepancies;
        this.issuer = issuer;
        this.props = props;
        this.executor = executor;
        this.tx = new TransactionTemplate(txManager);
        this.clock = clock;
    }

    /** Lance la comparaison en arrière-plan (appelé une fois le lot enregistré). */
    public void submit(UUID batchId) {
        executor.execute(() -> {
            try {
                reconcile(batchId, false);
            } catch (RuntimeException e) {
                log.error("Réconciliation du lot {} interrompue : {}", batchId, e.getClass().getSimpleName());
            }
        });
    }

    /**
     * @param manual vrai pour une relance demandée par un agent : un lot déjà RECONCILED peut alors être recomparé.
     * @return faux si le lot est déjà pris par un autre traitement (ou introuvable) : rien n'est fait.
     */
    public boolean reconcile(UUID batchId, boolean manual) {
        Instant now = clock.instant();
        Set<BatchStatus> from = manual
                ? EnumSet.of(BatchStatus.RECEIVED, BatchStatus.FAILED, BatchStatus.RECONCILED, BatchStatus.RECONCILING)
                : EnumSet.of(BatchStatus.RECEIVED, BatchStatus.FAILED, BatchStatus.RECONCILING);
        Integer claimed = tx.execute(s -> batches.claim(batchId, from, now, now.minus(props.batch().staleAfter())));
        if (claimed == null || claimed == 0) {
            return false;
        }
        try {
            compareAndStore(batchId, now);
        } catch (RuntimeException e) {
            String reason = e instanceof IssuerUnavailableException ? e.getMessage()
                    : "Erreur interne pendant la comparaison (" + e.getClass().getSimpleName() + ")";
            log.warn("Lot {} en échec : {}", batchId, reason);
            tx.executeWithoutResult(s -> batches.findById(batchId).ifPresent(b -> {
                b.markFailed(reason);
                batches.save(b);
            }));
        }
        return true;
    }

    private void compareAndStore(UUID batchId, Instant startedAt) {
        ClearingBatch batch = batches.findById(batchId).orElseThrow();
        List<Entry> clearing = items.findByBatchIdOrderByLineNo(batchId).stream().map(ReconciliationService::toEntry).toList();

        IssuerLedger ledger = issuer.fetchDay(batch.getBusinessDate());
        long issuerCaptures = sum(ledger.items(), ItemType.CAPTURE);
        long issuerRefunds = sum(ledger.items(), ItemType.REFUND);
        if (issuerCaptures != ledger.captureTotalCents() || issuerRefunds != ledger.refundTotalCents()) {
            throw new IssuerUnavailableException("Totaux de l'émetteur incohérents avec ses lignes");
        }
        List<Entry> issuerEntries = ledger.items().stream().map(i -> new Entry(i.transactionId(), i.type(),
                i.amountCents(), i.currency(), i.cardMasked(), i.merchantId(), i.authorizationCode())).toList();

        MatchResult result = Reconciler.compare(clearing, issuerEntries);
        Instant finishedAt = clock.instant();

        tx.executeWithoutResult(s -> persist(batch.getBatchId(), batch.getBusinessDate(), startedAt, finishedAt,
                clearing, issuerEntries.size(), issuerCaptures, issuerRefunds, result));
        log.info("Lot {} réconcilié : {} opérations comparables, {} écarts", batchId, result.matchedKeys(),
                result.findings().size());
    }

    private void persist(UUID batchId, java.time.LocalDate businessDate, Instant startedAt, Instant finishedAt,
                         List<Entry> clearing, int issuerCount, long issuerCaptures, long issuerRefunds,
                         MatchResult result) {
        ClearingBatch batch = batches.findById(batchId).orElseThrow();
        UUID runId = UUID.randomUUID();
        runs.save(new ReconciliationRun(runId, batchId, businessDate, startedAt, finishedAt, clearing.size(),
                issuerCount, result.matchedKeys(), result.findings().size(),
                sumEntries(clearing, ItemType.CAPTURE), sumEntries(clearing, ItemType.REFUND), issuerCaptures,
                issuerRefunds));

        Map<String, Discrepancy> existing = new HashMap<>();
        for (Discrepancy d : discrepancies.findByBatchId(batchId)) {
            existing.put(key(d.getTransactionId(), d.getType().name(), d.getKind().name()), d);
        }
        Set<String> seen = new HashSet<>();
        for (Finding f : result.findings()) {
            String k = key(f.transactionId(), f.type().name(), f.kind().name());
            seen.add(k);
            Discrepancy d = existing.get(k);
            if (d == null) {
                discrepancies.save(new Discrepancy(UUID.randomUUID(), batchId, runId, businessDate, f.transactionId(),
                        f.type(), f.kind(), f.clearingAmountCents(), f.issuerAmountCents(), f.detail(), finishedAt));
            } else if (d.getStatus() != DiscrepancyStatus.RESOLVED) {
                // Un écart déjà clos par un agent n'est pas rouvert ; les autres sont simplement mis à jour.
                d.seenAgain(runId, f.clearingAmountCents(), f.issuerAmountCents(), f.detail(), finishedAt);
                discrepancies.save(d);
            }
        }
        for (Map.Entry<String, Discrepancy> e : existing.entrySet()) {
            Discrepancy d = e.getValue();
            if (!seen.contains(e.getKey()) && d.getStatus() == DiscrepancyStatus.OPEN) {
                d.autoClear(runId, finishedAt);
                discrepancies.save(d);
            }
        }
        batch.markReconciled(finishedAt);
        batches.save(batch);
    }

    private static String key(UUID transactionId, String type, String kind) {
        return transactionId + "|" + type + "|" + kind;
    }

    private static Entry toEntry(ClearingItem i) {
        return new Entry(i.getTransactionId(), i.getType(), i.getAmountCents(), i.getCurrency(), i.getCardMasked(),
                i.getMerchantId(), i.getAuthorizationCode());
    }

    private static long sum(List<IssuerLedger.Item> list, ItemType type) {
        return list.stream().filter(i -> i.type() == type).mapToLong(IssuerLedger.Item::amountCents).sum();
    }

    private static long sumEntries(List<Entry> list, ItemType type) {
        return list.stream().filter(i -> i.type() == type).mapToLong(Entry::amountCents).sum();
    }
}
