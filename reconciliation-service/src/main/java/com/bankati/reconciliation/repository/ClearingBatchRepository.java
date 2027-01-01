package com.bankati.reconciliation.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.reconciliation.domain.BatchStatus;
import com.bankati.reconciliation.domain.ClearingBatch;

public interface ClearingBatchRepository extends JpaRepository<ClearingBatch, UUID> {

    Page<ClearingBatch> findAllByOrderByBusinessDateDescReceivedAtDesc(Pageable pageable);

    /**
     * Prend le lot pour le traiter, de façon atomique : une seule instance gagne (le UPDATE ne touche une ligne
     * que si le statut est encore l'un de ceux attendus). Un lot « en cours » n'est repris que s'il est resté
     * bloqué plus longtemps que staleBefore (le service qui le traitait s'est arrêté).
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update ClearingBatch b
               set b.status = com.bankati.reconciliation.domain.BatchStatus.RECONCILING,
                   b.attempts = b.attempts + 1, b.lastAttemptAt = :now, b.version = b.version + 1
             where b.batchId = :id and b.status in :from
               and (b.status <> com.bankati.reconciliation.domain.BatchStatus.RECONCILING
                    or b.lastAttemptAt is null or b.lastAttemptAt < :staleBefore)
            """)
    int claim(@Param("id") UUID id, @Param("from") Collection<BatchStatus> from, @Param("now") Instant now,
              @Param("staleBefore") Instant staleBefore);

    /** Lots à (re)traiter : jamais traités, en échec depuis assez longtemps, ou bloqués en cours. */
    @Query("""
            select b.batchId from ClearingBatch b
             where b.status = com.bankati.reconciliation.domain.BatchStatus.RECEIVED
                or (b.status = com.bankati.reconciliation.domain.BatchStatus.FAILED
                    and b.attempts < :maxAttempts and (b.lastAttemptAt is null or b.lastAttemptAt < :retryBefore))
                or (b.status = com.bankati.reconciliation.domain.BatchStatus.RECONCILING
                    and (b.lastAttemptAt is null or b.lastAttemptAt < :staleBefore))
            order by b.businessDate, b.receivedAt
            """)
    List<UUID> findDue(@Param("maxAttempts") int maxAttempts, @Param("retryBefore") Instant retryBefore,
                       @Param("staleBefore") Instant staleBefore);
}
