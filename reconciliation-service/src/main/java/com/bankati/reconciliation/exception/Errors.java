package com.bankati.reconciliation.exception;

import org.springframework.http.HttpStatus;

/** Fabrique des erreurs de l'API, avec leurs codes stables (ceux du contrat pour les appels internes). */
public final class Errors {

    private Errors() {
    }

    public static ApiException unauthenticated() {
        return new ApiException("UNAUTHENTICATED", HttpStatus.UNAUTHORIZED, "Authentification requise");
    }

    public static ApiException unauthorizedInternal() {
        return new ApiException("UNAUTHORIZED_INTERNAL", HttpStatus.UNAUTHORIZED, "Jeton interne absent ou invalide");
    }

    public static ApiException forbidden() {
        return new ApiException("FORBIDDEN", HttpStatus.FORBIDDEN, "Action non autorisée pour ce profil");
    }

    public static ApiException validation(String message) {
        return new ApiException("VALIDATION_ERROR", HttpStatus.BAD_REQUEST, message);
    }

    public static ApiException transactionNotFound() {
        return new ApiException("TRANSACTION_NOT_FOUND", HttpStatus.NOT_FOUND, "Transaction introuvable");
    }

    public static ApiException invalidTransition(String message) {
        return new ApiException("INVALID_STATE_TRANSITION", HttpStatus.CONFLICT, message);
    }

    public static ApiException idempotencyConflict() {
        return new ApiException("IDEMPOTENCY_CONFLICT", HttpStatus.CONFLICT,
                "Identifiant déjà utilisé avec un contenu différent");
    }

    public static ApiException refundExceedsCaptured() {
        return new ApiException("REFUND_EXCEEDS_CAPTURED", HttpStatus.CONFLICT,
                "Le cumul des remboursements dépasserait le montant capturé");
    }

    public static ApiException serviceUnavailable(String message) {
        return new ApiException("SERVICE_UNAVAILABLE", HttpStatus.SERVICE_UNAVAILABLE, message);
    }

    /** 404 volontaire aussi quand la ressource existe mais appartient à un autre porteur : on ne révèle pas son existence. */
    public static ApiException notFound(String code, String message) {
        return new ApiException(code, HttpStatus.NOT_FOUND, message);
    }

    public static ApiException conflict(String code, String message) {
        return new ApiException(code, HttpStatus.CONFLICT, message);
    }

    public static ApiException unprocessable(String code, String message) {
        return new ApiException(code, HttpStatus.UNPROCESSABLE_ENTITY, message);
    }

    public static ApiException checksumMismatch() {
        return new ApiException("CHECKSUM_MISMATCH", HttpStatus.BAD_REQUEST,
                "L'empreinte SHA-256 ne correspond pas au fichier reçu");
    }

    public static ApiException batchConflict() {
        return new ApiException("BATCH_CONFLICT", HttpStatus.CONFLICT,
                "Ce batchId existe déjà avec un fichier différent");
    }

    public static ApiException batchNotFound() {
        return new ApiException("BATCH_NOT_FOUND", HttpStatus.NOT_FOUND, "Lot inconnu");
    }
}
