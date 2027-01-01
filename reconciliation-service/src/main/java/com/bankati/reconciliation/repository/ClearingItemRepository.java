package com.bankati.reconciliation.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankati.reconciliation.domain.ClearingItem;

public interface ClearingItemRepository extends JpaRepository<ClearingItem, Long> {

    List<ClearingItem> findByBatchIdOrderByLineNo(UUID batchId);
}
