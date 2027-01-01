package com.bankati.reconciliation.domain;

/** RECEIVED : fichier enregistré. RECONCILING : comparaison en cours. RECONCILED : terminée. FAILED : comparaison impossible (reprise automatique). */
public enum BatchStatus {
    RECEIVED, RECONCILING, RECONCILED, FAILED
}
