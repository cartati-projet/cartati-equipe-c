package com.bankati.reconciliation.client;

/** L'émetteur est injoignable, trop lent ou renvoie des données incohérentes : le lot passe en FAILED et sera repris. */
public class IssuerUnavailableException extends RuntimeException {

    public IssuerUnavailableException(String message) {
        super(message);
    }
}
