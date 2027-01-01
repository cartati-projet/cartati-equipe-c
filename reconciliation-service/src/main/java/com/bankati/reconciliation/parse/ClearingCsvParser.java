package com.bankati.reconciliation.parse;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.bankati.reconciliation.domain.ItemType;

/**
 * Lit le fichier de compensation (contrat clearing-reconciliation, 9 colonnes, UTF-8, première ligne = en-tête).
 * Règles de sécurité : un numéro de carte complet est refusé (seul le format masqué 411111******1111 passe), et les
 * messages d'erreur ne reprennent JAMAIS la valeur lue, seulement le numéro de ligne et le nom de la colonne.
 */
@Component
public class ClearingCsvParser {

    public static final List<String> HEADER = List.of("transactionId", "authorizationCode", "type", "amountCents",
            "currency", "cardMasked", "merchantId", "status", "occurredAt");

    private static final Pattern MASKED = Pattern.compile("^[0-9]{6}\\*{6}[0-9]{4}$");
    private static final Pattern CURRENCY = Pattern.compile("^[A-Z]{3}$");
    private static final Pattern DIGITS = Pattern.compile("^[0-9]{1,15}$");
    private static final Pattern AUTH_CODE = Pattern.compile("^[A-Za-z0-9]{1,32}$");

    public record ParsedItem(int lineNo, UUID transactionId, String authorizationCode, ItemType type, long amountCents,
                             String currency, String cardMasked, UUID merchantId, String status, Instant occurredAt) {
    }

    public List<ParsedItem> parse(byte[] content) {
        String text = decode(content);
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        String[] lines = text.split("\r?\n", -1);
        if (lines.length == 0 || lines[0].isBlank()) {
            throw new CsvFormatException(1, "en-tête", "En-tête manquant");
        }
        String[] header = lines[0].strip().split(",", -1);
        if (!List.of(header).equals(HEADER)) {
            throw new CsvFormatException(1, "en-tête", "En-tête inattendu : attendu " + String.join(",", HEADER));
        }
        List<ParsedItem> items = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank()) {
                if (i == lines.length - 1) {
                    continue; // retour à la ligne final
                }
                throw new CsvFormatException(i + 1, "ligne", "Ligne vide au milieu du fichier");
            }
            items.add(parseLine(i + 1, line));
        }
        return items;
    }

    private ParsedItem parseLine(int lineNo, String line) {
        if (line.indexOf('"') >= 0) {
            throw new CsvFormatException(lineNo, "ligne", "Les guillemets ne sont pas acceptés");
        }
        String[] f = line.split(",", -1);
        if (f.length != HEADER.size()) {
            throw new CsvFormatException(lineNo, "ligne", "9 colonnes attendues, " + f.length + " trouvées");
        }
        UUID transactionId = uuid(lineNo, "transactionId", f[0]);
        String authorizationCode = f[1].isEmpty() ? null : f[1];
        if (authorizationCode != null && !AUTH_CODE.matcher(authorizationCode).matches()) {
            throw new CsvFormatException(lineNo, "authorizationCode", "Code d'autorisation invalide");
        }
        ItemType type;
        try {
            type = ItemType.valueOf(f[2]);
        } catch (IllegalArgumentException e) {
            throw new CsvFormatException(lineNo, "type", "CAPTURE ou REFUND attendu");
        }
        if (!DIGITS.matcher(f[3]).matches() || Long.parseLong(f[3]) < 1) {
            throw new CsvFormatException(lineNo, "amountCents", "Entier strictement positif attendu (centimes)");
        }
        long amount = Long.parseLong(f[3]);
        if (!CURRENCY.matcher(f[4]).matches()) {
            throw new CsvFormatException(lineNo, "currency", "Code devise ISO à 3 lettres attendu");
        }
        if (!MASKED.matcher(f[5]).matches()) {
            // Couvre aussi un numéro complet de 16 chiffres : refusé, et sa valeur n'est pas répétée.
            throw new CsvFormatException(lineNo, "cardMasked", "Format masqué attendu (6 chiffres, 6 étoiles, 4 chiffres)");
        }
        UUID merchantId = uuid(lineNo, "merchantId", f[6]);
        String expectedStatus = type == ItemType.CAPTURE ? "CAPTUREE" : "REMBOURSEE";
        if (!expectedStatus.equals(f[7])) {
            throw new CsvFormatException(lineNo, "status", expectedStatus + " attendu pour une ligne " + type);
        }
        Instant occurredAt;
        try {
            if (!f[8].endsWith("Z")) {
                throw new DateTimeParseException("pas UTC", f[8], 0);
            }
            occurredAt = Instant.parse(f[8]);
        } catch (DateTimeParseException e) {
            throw new CsvFormatException(lineNo, "occurredAt", "Date ISO 8601 en UTC attendue (se terminant par Z)");
        }
        return new ParsedItem(lineNo, transactionId, authorizationCode, type, amount, f[4], f[5], merchantId, f[7],
                occurredAt);
    }

    private static UUID uuid(int lineNo, String column, String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new CsvFormatException(lineNo, column, "UUID attendu");
        }
    }

    private static String decode(byte[] content) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(content)).toString();
        } catch (CharacterCodingException e) {
            throw new CsvFormatException(1, "fichier", "Le fichier n'est pas de l'UTF-8 valide");
        }
    }
}
