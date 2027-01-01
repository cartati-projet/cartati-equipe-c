package com.bankati.reconciliation.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.bankati.reconciliation.domain.Discrepancy;
import com.bankati.reconciliation.domain.DiscrepancyStatus;

public interface DiscrepancyRepository extends JpaRepository<Discrepancy, UUID>, JpaSpecificationExecutor<Discrepancy> {

    List<Discrepancy> findByBatchId(UUID batchId);

    long countByBatchIdAndStatus(UUID batchId, DiscrepancyStatus status);
}
