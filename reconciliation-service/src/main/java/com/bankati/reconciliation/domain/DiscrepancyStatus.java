package com.bankati.reconciliation.domain;

/** OPEN : à traiter. RESOLVED : clôturé par un agent. AUTO_CLEARED : disparu à une nouvelle comparaison (ex. écriture tardive). */
public enum DiscrepancyStatus {
    OPEN, RESOLVED, AUTO_CLEARED
}
