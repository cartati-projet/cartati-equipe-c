package com.bankati.issuer.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Compte : porte le solde et les provisions. Seule la source de vérité de l'argent.
 * Toute modification doit se faire sous verrou (AccountRepository.lockById) dans une transaction
 * qui écrit aussi la ligne de journal correspondante.
 */
@Entity
@Table(name = "account")
public class Account {

    @Id
    private UUID id;

    @Column(name = "holder_id", nullable = false)
    private UUID holderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountKind kind;

    @Column(nullable = false)
    private String currency;

    @Column(name = "balance_cents", nullable = false)
    private long balanceCents;

    @Column(name = "reserved_cents", nullable = false)
    private long reservedCents;

    /** Wrapper (et non long) pour que JPA reconnaisse une entité neuve (version null) et fasse un simple INSERT. */
    @Version
    private Long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Account() {
    }

    public Account(UUID holderId, AccountKind kind, String currency, Instant now) {
        this.id = UUID.randomUUID();
        this.holderId = holderId;
        this.kind = kind;
        this.currency = currency;
        this.createdAt = now;
    }

    /** Solde disponible = solde moins les provisions en cours. */
    public long available() {
        return balanceCents - reservedCents;
    }

    /** Réserve un montant (autorisation). Refuse si le disponible est insuffisant. */
    public void hold(long amountCents) {
        requirePositive(amountCents);
        if (available() < amountCents) {
            throw new IllegalStateException("Solde disponible insuffisant");
        }
        reservedCents += amountCents;
    }

    /** Libère une provision (reversal, expiration). */
    public void release(long amountCents) {
        requirePositive(amountCents);
        if (reservedCents < amountCents) {
            throw new IllegalStateException("Provision inférieure au montant à libérer");
        }
        reservedCents -= amountCents;
    }

    /** Transforme une provision en débit (capture). */
    public void capture(long amountCents) {
        release(amountCents);
        balanceCents -= amountCents;
    }

    public void credit(long amountCents) {
        requirePositive(amountCents);
        balanceCents += amountCents;
    }

    /** Débit direct (recharge d'une carte prépayée depuis le compte principal). */
    public void debit(long amountCents) {
        requirePositive(amountCents);
        if (available() < amountCents) {
            throw new IllegalStateException("Solde disponible insuffisant");
        }
        balanceCents -= amountCents;
    }

    private static void requirePositive(long amountCents) {
        if (amountCents <= 0) {
            throw new IllegalArgumentException("Le montant doit être strictement positif");
        }
    }

    public UUID getId() { return id; }
    public UUID getHolderId() { return holderId; }
    public AccountKind getKind() { return kind; }
    public String getCurrency() { return currency; }
    public long getBalanceCents() { return balanceCents; }
    public long getReservedCents() { return reservedCents; }
    public Instant getCreatedAt() { return createdAt; }
}
