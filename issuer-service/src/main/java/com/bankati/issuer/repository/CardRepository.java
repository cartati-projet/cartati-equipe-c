package com.bankati.issuer.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankati.issuer.domain.Card;

public interface CardRepository extends JpaRepository<Card, UUID> {

    Optional<Card> findByPanHash(String panHash);

    List<Card> findByHolderIdOrderByCreatedAtDesc(UUID holderId);

    List<Card> findAllByOrderByCreatedAtDesc();
}
