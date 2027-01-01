package com.bankati.reconciliation.match;

import java.util.List;

/** matchedKeys : opérations (transaction, type) présentes des deux côtés avec le même montant et les mêmes attributs. */
public record MatchResult(List<Finding> findings, int matchedKeys, int clearingKeys, int issuerKeys) {
}
