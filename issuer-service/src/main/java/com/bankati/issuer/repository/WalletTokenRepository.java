package com.bankati.issuer.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankati.issuer.domain.WalletStatus;
import com.bankati.issuer.domain.WalletToken;

public interface WalletTokenRepository extends JpaRepository<WalletToken, UUID> {

    boolean existsByCardIdAndStatus(UUID cardId, WalletStatus status);

    List<WalletToken> findByCardIdAndStatus(UUID cardId, WalletStatus status);
}
