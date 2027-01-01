package com.bankati.issuer.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Association carte réelle vers portefeuille mobile (produit « bonus »). Le jeton lui-même et le cryptogramme
 * à usage unique sont gérés par l'équipe B (tokenisation) : l'émetteur sait seulement qu'une carte est autorisée
 * à être utilisée sur le canal WALLET.
 */
@Entity
@Table(name = "wallet_token")
public class WalletToken {

    @Id
    private UUID id;

    @Column(name = "card_id", nullable = false)
    private UUID cardId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WalletStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected WalletToken() {
    }

    public WalletToken(UUID cardId, Instant now) {
        this.id = UUID.randomUUID();
        this.cardId = cardId;
        this.status = WalletStatus.ACTIVE;
        this.createdAt = now;
    }

    public void revoke() { this.status = WalletStatus.REVOKED; }

    public UUID getId() { return id; }
    public UUID getCardId() { return cardId; }
    public WalletStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
