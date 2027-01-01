package com.bankati.issuer.dto;

/**
 * Réponse à la création d'une carte. C'est la SEULE fois où le numéro complet et le CVV sont communiqués :
 * le CVV n'est pas stocké et le numéro n'est plus restitué ensuite. Ne jamais journaliser cet objet.
 */
public record CardCreatedResponse(CardResponse card, String number, String cvv) {

    @Override
    public String toString() {
        return "CardCreatedResponse[card=" + card.id() + ", number=***, cvv=***]";
    }
}
