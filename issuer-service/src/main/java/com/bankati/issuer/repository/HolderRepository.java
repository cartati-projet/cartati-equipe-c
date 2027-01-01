package com.bankati.issuer.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankati.issuer.domain.Holder;

public interface HolderRepository extends JpaRepository<Holder, UUID> {

    Optional<Holder> findByUserId(UUID userId);
}
