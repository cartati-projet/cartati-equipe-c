package com.bankati.issuer.service;

import java.util.UUID;

/**
 * Tokenisation du portefeuille : le coffre est tenu par le switch (équipe B). L'émetteur lui confie le numéro de
 * la carte au moment où le porteur l'ajoute à son portefeuille, et reçoit en échange un jeton qui n'a de sens
 * que pour le switch. Ce jeton remplace numéro + CVV dans le QR code du téléphone.
 */
public interface WalletTokenizer {

    /** Crée un jeton pour la carte (les jetons précédents de la même carte sont révoqués). Lève 503 si le switch est injoignable. */
    String enroll(UUID cardId, String pan, int expiryMonth, int expiryYear);

    /** Révoque tous les jetons de la carte. */
    void revoke(UUID cardId);
}
