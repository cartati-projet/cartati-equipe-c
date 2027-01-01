package com.bankati.issuer.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bankati.issuer.domain.LedgerEntry;
import com.bankati.issuer.domain.LedgerType;
import com.bankati.issuer.dto.LedgerRow;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    Page<LedgerEntry> findByAccountIdOrderByCreatedAtDesc(UUID accountId, Pageable pageable);

    @Query(value="select new com.bankati.issuer.dto.LedgerRow(l.transactionId, p.authorizationCode, l.type, l.amountCents, "
            + "p.currency, c.bin, c.last4, p.merchantId, l.createdAt) "
            + "from LedgerEntry l, PaymentAuthorization p, Card c "
            + "where p.transactionId = l.transactionId and c.id = p.cardId "
            + "and l.type in :types and l.createdAt >= :from and l.createdAt < :to "
            + "order by l.createdAt, l.id",
            countQuery = "select count(l) from LedgerEntry l, PaymentAuthorization p, Card c "
            + "where p.transactionId = l.transactionId and c.id = p.cardId "
            + "and l.type in :types and l.createdAt >= :from and l.createdAt < :to")
    Page<LedgerRow> findRows(@Param("types") Collection<LedgerType> types, @Param("from") Instant from,
                             @Param("to") Instant to, Pageable pageable);

    @Query("select coalesce(sum(l.amountCents), 0) from LedgerEntry l "
            + "where l.type = :type and l.createdAt >= :from and l.createdAt < :to")
    long sumAmount(@Param("type") LedgerType type, @Param("from") Instant from, @Param("to") Instant to);

    @Query("select coalesce(sum(l.balanceDeltaCents), 0) from LedgerEntry l where l.accountId = :accountId")
    long sumBalanceDelta(@Param("accountId") UUID accountId);

    @Query("select coalesce(sum(l.reservedDeltaCents), 0) from LedgerEntry l where l.accountId = :accountId")
    long sumReservedDelta(@Param("accountId") UUID accountId);
}
