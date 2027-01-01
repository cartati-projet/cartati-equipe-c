package com.bankati.reconciliation.parse;

/** Fichier illisible. Ne contient jamais la valeur fautive (elle pourrait être un numéro de carte). */
public class CsvFormatException extends RuntimeException {

    private final int line;
    private final String column;

    public CsvFormatException(int line, String column, String message) {
        super("Ligne " + line + ", colonne " + column + " : " + message);
        this.line = line;
        this.column = column;
    }

    public int getLine() { return line; }
    public String getColumn() { return column; }
}
