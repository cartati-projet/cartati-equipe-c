package com.bankati.issuer.service;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.bankati.issuer.dto.CardResponse;
import com.bankati.issuer.dto.WalletEnrollmentResponse;
import com.bankati.issuer.security.AuthenticatedUser;

/**
 * Ajout et retrait d'une carte du portefeuille. L'appel au switch ne se fait jamais dans une transaction de base :
 * on lit, puis on appelle, puis on enregistre. Si l'enregistrement échoue après la création du jeton, le jeton est révoqué.
 */
@Service
public class WalletService {

    private final CardService cards;
    private final WalletTokenizer tokenizer;

    public WalletService(CardService cards, WalletTokenizer tokenizer) {
        this.cards = cards;
        this.tokenizer = tokenizer;
    }

    public WalletEnrollmentResponse enroll(AuthenticatedUser user, UUID cardId) {
        CardService.WalletMaterial material = cards.walletMaterial(user, cardId);
        String token = tokenizer.enroll(cardId, material.pan(), material.expiryMonth(), material.expiryYear());
        try {
            CardResponse card = cards.addToWallet(user, cardId);
            return new WalletEnrollmentResponse(card, token);
        } catch (RuntimeException e) {
            tokenizer.revoke(cardId);
            throw e;
        }
    }

    public CardResponse remove(AuthenticatedUser user, UUID cardId) {
        // D'abord retirer côté émetteur : dès cet instant, plus aucun paiement WALLET n'est accepté pour cette carte.
        CardResponse card = cards.removeFromWallet(user, cardId);
        tokenizer.revoke(cardId);
        return card;
    }
}
