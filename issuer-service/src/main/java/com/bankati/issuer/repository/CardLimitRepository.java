package com.bankati.issuer.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankati.issuer.domain.CardLimit;

public interface CardLimitRepository extends JpaRepository<CardLimit, UUID> {
}
