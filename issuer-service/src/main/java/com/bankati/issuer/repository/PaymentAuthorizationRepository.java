package com.bankati.issuer.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bankati.issuer.domain.AuthStatus;
import com.bankati.issuer.domain.PaymentAuthorization;

import jakarta.persistence.LockModeType;

public interface PaymentAuthorizationRepository extends JpaRepository<PaymentAuthorization, UUID> {

    /** Verrouille la transaction : capture, reversal et remboursement d'une même transaction s'exécutent l'un après l'autre. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentAuthorization p where p.transactionId = :id")
    Optional<PaymentAuthorization> lockById(@Param("id") UUID id);

    /** Cumul des montants acceptés sur une carte depuis un instant (plafonds journalier et mensuel). */
    @Query("select coalesce(sum(p.amountCents), 0) from PaymentAuthorization p "
            + "where p.cardId = :cardId and p.status in :statuses and p.createdAt >= :from "
            + "and p.transactionId <> :excluded")
    long sumAmountSince(@Param("cardId") UUID cardId, @Param("statuses") Collection<AuthStatus> statuses,
                        @Param("from") Instant from, @Param("excluded") UUID excluded);

    List<PaymentAuthorization> findByStatusAndExpiresAtBefore(AuthStatus status, Instant instant);

    @Query("select p.transactionId from PaymentAuthorization p, OtpChallenge o "
            + "where o.transactionId = p.transactionId and p.status = :status and o.expiresAt < :now")
    List<UUID> findPendingWithExpiredOtp(@Param("status") AuthStatus status, @Param("now") Instant now);
}
