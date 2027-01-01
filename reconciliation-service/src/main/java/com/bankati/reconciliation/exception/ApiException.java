package com.bankati.reconciliation.exception;

import org.springframework.http.HttpStatus;

/**
 * Erreur technique ou de règle d'accès, rendue en RFC 7807 avec un champ "code" stable.
 * Attention : un refus métier d'un paiement (solde insuffisant...) n'est PAS une ApiException :
 * c'est une réponse 200 avec le statut REFUSEE.
 */
public class ApiException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public ApiException(String code, HttpStatus status, String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public String getCode() { return code; }
    public HttpStatus getStatus() { return status; }
}
