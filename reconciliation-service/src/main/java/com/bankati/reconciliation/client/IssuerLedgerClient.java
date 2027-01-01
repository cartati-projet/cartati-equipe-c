package com.bankati.reconciliation.client;

import java.time.LocalDate;

/** Accès au journal de l'émetteur. Jamais d'accès direct à sa base : on passe uniquement par son API. */
public interface IssuerLedgerClient {

    /** Lit toutes les pages du jour. Lève IssuerUnavailableException si l'émetteur ne répond pas correctement. */
    IssuerLedger fetchDay(LocalDate businessDate);
}
