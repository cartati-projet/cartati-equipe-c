package com.bankati.issuer.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Code OTP d'un paiement en ligne. Seule l'empreinte du code est stockée, jamais le code. */
@Entity
@Table(name = "otp_challenge")
public class OtpChallenge {

    @Id
    @Column(name = "transaction_id")
    private UUID transactionId;

    @Column(name = "code_hash", nullable = false)
    private String codeHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private int attempts;

    protected OtpChallenge() {
    }

    public OtpChallenge(UUID transactionId, String codeHash, Instant expiresAt) {
        this.transactionId = transactionId;
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
    }

    public boolean isExpiredAt(Instant now) { return !now.isBefore(expiresAt); }
    public int registerAttempt() { return ++attempts; }

    public UUID getTransactionId() { return transactionId; }
    public String getCodeHash() { return codeHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public int getAttempts() { return attempts; }
}
