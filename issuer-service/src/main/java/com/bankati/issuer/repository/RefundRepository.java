package com.bankati.issuer.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankati.issuer.domain.Refund;

public interface RefundRepository extends JpaRepository<Refund, UUID> {
}
