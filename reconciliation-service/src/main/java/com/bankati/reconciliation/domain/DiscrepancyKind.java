package com.bankati.reconciliation.domain;

/**
 * Nature d'un écart.
 * MISSING_AT_ISSUER : le switch a compensé une opération que l'émetteur n'a jamais enregistrée (la banque n'a pas débité).
 * MISSING_IN_CLEARING : l'émetteur a débité ou remboursé, mais le switch ne l'a pas compensée (la banque a payé à tort ou en retard).
 * AMOUNT_MISMATCH : les deux côtés connaissent l'opération mais pas pour le même montant.
 * ATTRIBUTE_MISMATCH : montant identique, mais devise, carte, commerçant ou code d'autorisation différent.
 * DUPLICATE_IN_CLEARING / DUPLICATE_AT_ISSUER : une même capture figure deux fois d'un côté.
 */
public enum DiscrepancyKind {
    MISSING_AT_ISSUER, MISSING_IN_CLEARING, AMOUNT_MISMATCH, ATTRIBUTE_MISMATCH,
    DUPLICATE_IN_CLEARING, DUPLICATE_AT_ISSUER
}
