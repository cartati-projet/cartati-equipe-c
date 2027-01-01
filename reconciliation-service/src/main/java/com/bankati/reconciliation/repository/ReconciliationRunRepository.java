package com.bankati.reconciliation.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankati.reconciliation.domain.ReconciliationRun;

public interface ReconciliationRunRepository extends JpaRepository<ReconciliationRun, UUID> {

    List<ReconciliationRun> findByBatchIdOrderByFinishedAtDesc(UUID batchId);
}
