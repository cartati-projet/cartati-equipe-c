package com.bankati.issuer.domain;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Plafonds d'une carte. Le porteur règle ses plafonds, mais jamais au-delà des plafonds maximaux
 * (ceiling) fixés par la banque. Ces valeurs sont en base, pas dans le code : on peut ajouter
 * ou changer une tranche sans redéployer.
 */
@Entity
@Table(name = "card_limit")
public class CardLimit {

    @Id
    @Column(name = "card_id")
    private UUID cardId;

    @Column(name = "per_tx_cents", nullable = false)
    private long perTxCents;

    @Column(name = "daily_cents", nullable = false)
    private long dailyCents;

    @Column(name = "monthly_cents", nullable = false)
    private long monthlyCents;

    @Column(name = "per_tx_ceiling_cents", nullable = false)
    private long perTxCeilingCents;

    @Column(name = "daily_ceiling_cents", nullable = false)
    private long dailyCeilingCents;

    @Column(name = "monthly_ceiling_cents", nullable = false)
    private long monthlyCeilingCents;

    protected CardLimit() {
    }

    public CardLimit(UUID cardId, long perTx, long daily, long monthly) {
        this.cardId = cardId;
        this.perTxCents = perTx;
        this.dailyCents = daily;
        this.monthlyCents = monthly;
        this.perTxCeilingCents = perTx;
        this.dailyCeilingCents = daily;
        this.monthlyCeilingCents = monthly;
    }

    /** Fixe les plafonds maximaux (réservé à la banque) ; les plafonds courants sont ramenés dessous. */
    public void setCeilings(long perTx, long daily, long monthly) {
        this.perTxCeilingCents = perTx;
        this.dailyCeilingCents = daily;
        this.monthlyCeilingCents = monthly;
        this.perTxCents = Math.min(this.perTxCents, perTx);
        this.dailyCents = Math.min(this.dailyCents, daily);
        this.monthlyCents = Math.min(this.monthlyCents, monthly);
    }

    /** Règle les plafonds courants ; l'appelant a déjà vérifié qu'ils respectent les maxima. */
    public void setCurrent(long perTx, long daily, long monthly) {
        this.perTxCents = perTx;
        this.dailyCents = daily;
        this.monthlyCents = monthly;
    }

    public UUID getCardId() { return cardId; }
    public long getPerTxCents() { return perTxCents; }
    public long getDailyCents() { return dailyCents; }
    public long getMonthlyCents() { return monthlyCents; }
    public long getPerTxCeilingCents() { return perTxCeilingCents; }
    public long getDailyCeilingCents() { return dailyCeilingCents; }
    public long getMonthlyCeilingCents() { return monthlyCeilingCents; }
}
