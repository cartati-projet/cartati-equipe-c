package com.bankati.issuer.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.Holder;
import com.bankati.issuer.exception.Errors;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.repository.HolderRepository;
import com.bankati.issuer.security.AuthenticatedUser;

/**
 * Règles d'accès aux ressources : un CLIENT ne voit que les siennes, un AGENT ou un ADMIN voient tout.
 * Quand une ressource existe mais appartient à un autre porteur, on répond 404 (comme si elle n'existait pas) :
 * on ne révèle jamais l'existence de la carte ou du compte d'un autre.
 */
@Component
public class AccessService {

    private final HolderRepository holders;
    private final AccountRepository accounts;
    private final CardRepository cards;

    public AccessService(HolderRepository holders, AccountRepository accounts, CardRepository cards) {
        this.holders = holders;
        this.accounts = accounts;
        this.cards = cards;
    }

    public void requireStaff(AuthenticatedUser user) {
        if (!user.isStaff()) {
            throw Errors.forbidden();
        }
    }

    public Holder holder(UUID holderId, AuthenticatedUser user) {
        Holder holder = holders.findById(holderId)
                .orElseThrow(() -> Errors.notFound("HOLDER_NOT_FOUND", "Porteur introuvable"));
        if (!user.isStaff() && !holder.getUserId().equals(user.userId())) {
            throw Errors.notFound("HOLDER_NOT_FOUND", "Porteur introuvable");
        }
        return holder;
    }

    public Holder holderOfUser(AuthenticatedUser user) {
        return holders.findByUserId(user.userId())
                .orElseThrow(() -> Errors.notFound("HOLDER_NOT_FOUND", "Aucun profil porteur pour cet utilisateur"));
    }

    public Account account(UUID accountId, AuthenticatedUser user) {
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> Errors.notFound("ACCOUNT_NOT_FOUND", "Compte introuvable"));
        checkOwner(account.getHolderId(), user, "ACCOUNT_NOT_FOUND", "Compte introuvable");
        return account;
    }

    public Card card(UUID cardId, AuthenticatedUser user) {
        Card card = cards.findById(cardId)
                .orElseThrow(() -> Errors.notFound("CARD_NOT_FOUND", "Carte introuvable"));
        checkOwner(card.getHolderId(), user, "CARD_NOT_FOUND", "Carte introuvable");
        return card;
    }

    private void checkOwner(UUID holderId, AuthenticatedUser user, String code, String message) {
        if (user.isStaff()) {
            return;
        }
        Holder holder = holders.findById(holderId).orElseThrow(() -> Errors.notFound(code, message));
        if (!holder.getUserId().equals(user.userId())) {
            throw Errors.notFound(code, message);
        }
    }
}
