package com.bankati.issuer.dto;

/**
 * Réponse à « ajouter au portefeuille ». Le jeton n'est donné qu'ici, une seule fois : le téléphone l'affiche en
 * QR code. Ne jamais le journaliser.
 */
public record WalletEnrollmentResponse(CardResponse card, String walletToken) {

    @Override
    public String toString() {
        return "WalletEnrollmentResponse[card=" + card.id() + ", walletToken=***]";
    }
}
