package com.bankati.issuer.service;

/** Algorithme de Luhn : chiffre de contrôle des numéros de carte. */
public final class Luhn {

    private Luhn() {
    }

    /** Calcule le chiffre de contrôle à ajouter à la fin de {@code partialNumber} (chiffres uniquement). */
    public static int checkDigit(String partialNumber) {
        int sum = 0;
        boolean doubleIt = true; // on part de la droite : le dernier chiffre du préfixe est doublé
        for (int i = partialNumber.length() - 1; i >= 0; i--) {
            int d = partialNumber.charAt(i) - '0';
            if (d < 0 || d > 9) {
                throw new IllegalArgumentException("Chiffres uniquement");
            }
            if (doubleIt) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            doubleIt = !doubleIt;
        }
        return (10 - (sum % 10)) % 10;
    }

    /** Vrai si le numéro complet (avec son chiffre de contrôle) est valide. */
    public static boolean isValid(String fullNumber) {
        if (fullNumber == null || fullNumber.length() < 2) {
            return false;
        }
        for (int i = 0; i < fullNumber.length(); i++) {
            if (!Character.isDigit(fullNumber.charAt(i))) {
                return false;
            }
        }
        String body = fullNumber.substring(0, fullNumber.length() - 1);
        return checkDigit(body) == fullNumber.charAt(fullNumber.length() - 1) - '0';
    }
}
