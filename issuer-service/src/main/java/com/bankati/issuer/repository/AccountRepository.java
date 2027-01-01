package com.bankati.issuer.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.AccountKind;

import jakarta.persistence.LockModeType;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    /**
     * Lecture avec verrou d'écriture (SELECT ... FOR UPDATE). À utiliser dans toute transaction qui
     * modifie un solde : deux paiements simultanés sur le même compte passent l'un après l'autre.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> lockById(@Param("id") UUID id);

    List<Account> findByHolderId(UUID holderId);

    List<Account> findByHolderIdAndKind(UUID holderId, AccountKind kind);
}
