package com.bankati.issuer.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Porteur de carte : lié à un utilisateur CLIENT du socle (userId), qui reste seul maître de l'identité. */
@Entity
@Table(name = "holder")
public class Holder {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Holder() {
    }

    public Holder(UUID userId, String fullName, Instant now) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.fullName = fullName;
        this.createdAt = now;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getFullName() { return fullName; }
    public Instant getCreatedAt() { return createdAt; }
}
