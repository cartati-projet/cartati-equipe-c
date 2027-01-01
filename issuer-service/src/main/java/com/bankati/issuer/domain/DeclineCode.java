package com.bankati.issuer.domain;

/**
 * Codes de refus communs (règle commune n°5). Aucun autre code ne doit sortir d'ici
 * tant que le contrat switch-issuer n'a pas été modifié par les trois équipes.
 */
public enum DeclineCode {
    SOLDE_INSUFFISANT,
    CARTE_BLOQUEE,
    CARTE_EXPIREE,
    PLAFOND_DEPASSE,
    OTP_INVALIDE,
    SUSPICION_FRAUDE,
    BANQUE_INDISPONIBLE
}
