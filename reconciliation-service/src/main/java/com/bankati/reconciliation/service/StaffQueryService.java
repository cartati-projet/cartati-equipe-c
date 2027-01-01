package com.bankati.reconciliation.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.reconciliation.domain.ClearingBatch;
import com.bankati.reconciliation.domain.Discrepancy;
import com.bankati.reconciliation.domain.DiscrepancyKind;
import com.bankati.reconciliation.domain.DiscrepancyStatus;
import com.bankati.reconciliation.dto.BatchView;
import com.bankati.reconciliation.dto.DiscrepancyView;
import com.bankati.reconciliation.dto.PageView;
import com.bankati.reconciliation.dto.RunView;
import com.bankati.reconciliation.exception.Errors;
import com.bankati.reconciliation.repository.ClearingBatchRepository;
import com.bankati.reconciliation.repository.DiscrepancyRepository;
import com.bankati.reconciliation.repository.ReconciliationRunRepository;
import com.bankati.reconciliation.security.AuthenticatedUser;

import jakarta.persistence.criteria.Predicate;

/** Consultation et traitement des écarts par les agents et administrateurs (JWT). Les clients n'ont aucun accès. */
@Service
public class StaffQueryService {

    private final ClearingBatchRepository batches;
    private final ReconciliationRunRepository runs;
    private final DiscrepancyRepository discrepancies;
    private final Clock clock;

    public StaffQueryService(ClearingBatchRepository batches, ReconciliationRunRepository runs,
                             DiscrepancyRepository discrepancies, Clock clock) {
        this.batches = batches;
        this.runs = runs;
        this.discrepancies = discrepancies;
        this.clock = clock;
    }

    public static void requireStaff(AuthenticatedUser user) {
        if (!user.isStaff()) {
            throw Errors.forbidden();
        }
    }

    @Transactional(readOnly = true)
    public PageView<BatchView> listBatches(AuthenticatedUser user, int page, int size) {
        requireStaff(user);
        return PageView.of(batches.findAllByOrderByBusinessDateDescReceivedAtDesc(pageRequest(page, size))
                .map(b -> BatchView.from(b, open(b.getBatchId()))));
    }

    @Transactional(readOnly = true)
    public BatchView getBatch(AuthenticatedUser user, UUID batchId) {
        requireStaff(user);
        ClearingBatch b = batches.findById(batchId).orElseThrow(Errors::batchNotFound);
        return BatchView.from(b, open(batchId));
    }

    @Transactional(readOnly = true)
    public List<RunView> runsOf(AuthenticatedUser user, UUID batchId) {
        requireStaff(user);
        batches.findById(batchId).orElseThrow(Errors::batchNotFound);
        return runs.findByBatchIdOrderByFinishedAtDesc(batchId).stream().map(RunView::from).toList();
    }

    @Transactional(readOnly = true)
    public PageView<DiscrepancyView> listDiscrepancies(AuthenticatedUser user, UUID batchId, LocalDate date,
                                                       DiscrepancyStatus status, DiscrepancyKind kind, int page,
                                                       int size) {
        requireStaff(user);
        Specification<Discrepancy> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (batchId != null) {
                p.add(cb.equal(root.get("batchId"), batchId));
            }
            if (date != null) {
                p.add(cb.equal(root.get("businessDate"), date));
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            if (kind != null) {
                p.add(cb.equal(root.get("kind"), kind));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        PageRequest pr = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        return PageView.of(discrepancies.findAll(spec, pr).map(DiscrepancyView::from));
    }

    @Transactional
    public DiscrepancyView resolve(AuthenticatedUser user, UUID discrepancyId, String note) {
        requireStaff(user);
        Discrepancy d = discrepancies.findById(discrepancyId)
                .orElseThrow(() -> Errors.notFound("DISCREPANCY_NOT_FOUND", "Écart introuvable"));
        if (d.getStatus() == DiscrepancyStatus.RESOLVED) {
            return DiscrepancyView.from(d); // idempotent : déjà clos
        }
        d.resolve(user.userId(), note, clock.instant());
        return DiscrepancyView.from(discrepancies.save(d));
    }

    private long open(UUID batchId) {
        return discrepancies.countByBatchIdAndStatus(batchId, DiscrepancyStatus.OPEN);
    }

    private static PageRequest pageRequest(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200));
    }
}
