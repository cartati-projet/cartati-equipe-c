package com.bankati.issuer.domain;

/**
 * Statuts partagés par les trois équipes (règle commune n°4 du cahier des charges).
 * Transitions autorisées : EN_ATTENTE vers AUTORISEE, REFUSEE ou ANNULEE ;
 * AUTORISEE vers CAPTUREE ou ANNULEE ; CAPTUREE vers REMBOURSEE.
 */
public enum AuthStatus {
    EN_ATTENTE, AUTORISEE, REFUSEE, ANNULEE, CAPTUREE, REMBOURSEE
}
