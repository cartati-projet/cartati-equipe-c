package com.bankati.reconciliation.match;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.bankati.reconciliation.domain.DiscrepancyKind;
import com.bankati.reconciliation.domain.ItemType;

/**
 * Compare deux listes d'opérations. Fonction pure (aucune base, aucun appel réseau) : c'est le cœur de la
 * réconciliation et la partie la plus facile à tester.
 *
 * Clé de comparaison : (transactionId, type). Plusieurs REFUND d'une même transaction sont normaux (remboursements
 * partiels) : on compare alors leur SOMME. Deux CAPTURE de la même transaction sont une anomalie, jamais un cas normal.
 */
public final class Reconciler {

    private Reconciler() {
    }

    private record Key(UUID transactionId, ItemType type) {
    }

    private record Group(List<Entry> entries, long total) {
    }

    public static MatchResult compare(List<Entry> clearing, List<Entry> issuer) {
        Map<Key, Group> left = group(clearing);
        Map<Key, Group> right = group(issuer);

        List<Finding> findings = new ArrayList<>();
        int matched = 0;

        for (Map.Entry<Key, Group> e : left.entrySet()) {
            Key key = e.getKey();
            Group c = e.getValue();
            Group i = right.get(key);
            boolean ok = true;

            if (key.type() == ItemType.CAPTURE && c.entries().size() > 1) {
                findings.add(new Finding(key.transactionId(), key.type(), DiscrepancyKind.DUPLICATE_IN_CLEARING,
                        c.total(), i == null ? null : i.total(),
                        "La capture figure " + c.entries().size() + " fois dans le fichier du switch"));
                ok = false;
            }
            if (i != null && key.type() == ItemType.CAPTURE && i.entries().size() > 1) {
                findings.add(new Finding(key.transactionId(), key.type(), DiscrepancyKind.DUPLICATE_AT_ISSUER,
                        c.total(), i.total(),
                        "La capture figure " + i.entries().size() + " fois dans le journal de l'émetteur"));
                ok = false;
            }
            if (i == null) {
                findings.add(new Finding(key.transactionId(), key.type(), DiscrepancyKind.MISSING_AT_ISSUER,
                        c.total(), null, "Présente dans le fichier du switch, absente du journal de l'émetteur"));
                continue;
            }
            boolean duplicated = key.type() == ItemType.CAPTURE && (c.entries().size() > 1 || i.entries().size() > 1);
            if (!duplicated) {
                if (c.total() != i.total()) {
                    findings.add(new Finding(key.transactionId(), key.type(), DiscrepancyKind.AMOUNT_MISMATCH,
                            c.total(), i.total(), "Montant du switch " + c.total() + " centimes, de l'émetteur "
                            + i.total() + " centimes (écart " + Math.abs(c.total() - i.total()) + ")"));
                    ok = false;
                } else if (c.entries().size() == 1 && i.entries().size() == 1) {
                    String diff = attributeDifferences(c.entries().get(0), i.entries().get(0));
                    if (!diff.isEmpty()) {
                        findings.add(new Finding(key.transactionId(), key.type(), DiscrepancyKind.ATTRIBUTE_MISMATCH,
                                c.total(), i.total(), "Champs différents : " + diff));
                        ok = false;
                    }
                }
            }
            if (ok) {
                matched++;
            }
        }
        for (Map.Entry<Key, Group> e : right.entrySet()) {
            if (!left.containsKey(e.getKey())) {
                findings.add(new Finding(e.getKey().transactionId(), e.getKey().type(),
                        DiscrepancyKind.MISSING_IN_CLEARING, null, e.getValue().total(),
                        "Présente dans le journal de l'émetteur, absente du fichier du switch"));
            }
        }
        findings.sort(Comparator.comparing((Finding f) -> f.transactionId().toString())
                .thenComparing(Finding::type).thenComparing(Finding::kind));
        return new MatchResult(List.copyOf(findings), matched, left.size(), right.size());
    }

    private static Map<Key, Group> group(List<Entry> entries) {
        Map<Key, List<Entry>> byKey = new LinkedHashMap<>();
        for (Entry entry : entries) {
            byKey.computeIfAbsent(new Key(entry.transactionId(), entry.type()), k -> new ArrayList<>()).add(entry);
        }
        Map<Key, Group> result = new LinkedHashMap<>();
        byKey.forEach((k, list) -> result.put(k, new Group(list, list.stream().mapToLong(Entry::amountCents).sum())));
        return result;
    }

    /** Liste les NOMS des champs différents (pas leurs valeurs : le numéro masqué est déjà non sensible, mais inutile ici). */
    private static String attributeDifferences(Entry a, Entry b) {
        List<String> diffs = new ArrayList<>();
        if (!a.currency().equals(b.currency())) {
            diffs.add("currency");
        }
        if (!a.cardMasked().equals(b.cardMasked())) {
            diffs.add("cardMasked");
        }
        if (!a.merchantId().equals(b.merchantId())) {
            diffs.add("merchantId");
        }
        if (a.authorizationCode() != null && b.authorizationCode() != null
                && !a.authorizationCode().equals(b.authorizationCode())) {
            diffs.add("authorizationCode");
        }
        return String.join(", ", diffs);
    }
}
