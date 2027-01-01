# reconciliation-service (Équipe C – banque émettrice)

Port **8087**, base `reconciliation_db`, route gateway `/api/reconciliation/**` (agents et administrateurs seulement).
Contrats : `clearing-reconciliation` (reçu de l'équipe B) et `reconciliation-issuer` (appel vers notre `issuer-service`).

> **État** : code écrit sans pouvoir être compilé ni exécuté ici (Maven Central bloqué). La logique de comparaison et la lecture
> du CSV ont été compilées et exécutées isolément (sans Spring) ; le reste est à valider par `mvn -pl reconciliation-service -am test`.

## Ce que fait le service

1. **Reçoit** chaque soir le fichier de compensation du switch : `POST /internal/clearing-files` (multipart : `metadata` JSON + `file` CSV).
2. **Contrôle** : empreinte SHA-256, idempotence sur `batchId`, lecture stricte du CSV, cohérence du nombre de lignes et des totaux.
3. **Compare** (en arrière-plan, après la réponse 202) avec le journal de l'émetteur lu **par son API** `GET /internal/ledger` (jamais par sa base).
4. **Enregistre les écarts** et les met à disposition des agents, qui les traitent et les clôturent avec une justification.

## Réponses du contrat

| Cas | Réponse |
|---|---|
| nouveau lot valide | **202** `{batchId, status: RECEIVED, receivedAt}` |
| même `batchId`, même fichier | **200**, aucun retraitement |
| même `batchId`, fichier différent | **409** `BATCH_CONFLICT` |
| empreinte fausse | **400** `CHECKSUM_MISMATCH` (rien n'est enregistré) |
| CSV illisible, numéro de carte complet, totaux faux | **400** `VALIDATION_ERROR` (rien n'est enregistré, la valeur fautive n'est jamais répétée) |
| jeton interne absent | **401** `UNAUTHORIZED_INTERNAL` |
| `GET /internal/clearing-files/{id}` | état `RECEIVED` / `RECONCILED` / `FAILED`, ou **404** `BATCH_NOT_FOUND` |

`FAILED` du contrat = la comparaison n'a pas pu aboutir (émetteur injoignable). Un lot en cours de comparaison est vu comme `RECEIVED` par le switch.

## Algorithme de comparaison

Clé = **(transactionId, type)**. Les deux côtés sont groupés par clé ; plusieurs remboursements d'une même transaction sont normaux (partiels) : on compare leur **somme**.

| Écart | Signification |
|---|---|
| `MISSING_AT_ISSUER` | le switch a compensé, la banque n'a rien enregistré |
| `MISSING_IN_CLEARING` | la banque a débité ou remboursé, le switch ne l'a pas compensé |
| `AMOUNT_MISMATCH` | les deux connaissent l'opération, pas pour le même montant (les deux montants sont gardés) |
| `ATTRIBUTE_MISMATCH` | même montant, mais devise, carte, commerçant ou code d'autorisation différent (seuls les noms des champs sont notés) |
| `DUPLICATE_IN_CLEARING` / `DUPLICATE_AT_ISSUER` | une même **capture** figure deux fois d'un côté |

Chaque comparaison crée un `reconciliation_run` (comptes, totaux des deux côtés, différence). Un écart est **unique** par (lot, transaction, type, nature) : relancer ne le duplique pas.
Cycle d'un écart : `OPEN` → `RESOLVED` (agent, avec note obligatoire) ou `AUTO_CLEARED` (disparu à une relance, par exemple écriture tardive de l'émetteur). Un écart `RESOLVED` n'est jamais rouvert ; un `AUTO_CLEARED` qui réapparaît redevient `OPEN`.

## Pannes (mode panne de la soutenance)

* L'appel à l'émetteur est fait **hors transaction**, avec délai de 30 s (contrat). S'il échoue, le lot passe `FAILED` avec la raison, **jamais** `RECONCILED` sans comparaison.
* `ReconciliationJob` (toutes les 60 s) reprend : les lots `RECEIVED` (service arrêté juste après réception), `FAILED` (après `retry-delay`, 5 essais max) et `RECONCILING` bloqués depuis plus de `stale-after`.
* La prise d'un lot est atomique (`UPDATE ... WHERE status IN (...)`) : deux instances ne traitent pas le même lot.
* Un fichier n'est jamais perdu : il est enregistré avant toute comparaison.

## Endpoints agents (JWT AGENT ou ADMIN ; un CLIENT reçoit 403)

* `GET /api/reconciliation/batches` · `GET .../batches/{id}` · `GET .../batches/{id}/runs`
* `POST .../batches/{id}/reconcile` : relance immédiate (par exemple après correction côté émetteur)
* `GET /api/reconciliation/discrepancies?batchId=&date=&status=&kind=` · `POST .../discrepancies/{id}/resolve` `{"note": "..."}`

## Lancer

Toute la plateforme d'un coup (socle + équipe C) : `cp .env.example .env`, remplir `.env`, puis `docker compose up -d --build` à la racine. La gateway est sur `http://localhost:8080`.
Version développement, avec Maven :

```bash
docker compose up -d postgres        # crée aussi reconciliation_db
export DB_PASSWORD=... JWT_SECRET=... INTERNAL_API_TOKEN=...   # les MÊMES que issuer-service
mvn -pl reconciliation-service spring-boot:run
```

Démonstration complète avec de vrais écarts (issuer-service lancé, avec des paiements capturés ce jour-là) :

```bash
INTERNAL_API_TOKEN=... ./reconciliation-service/demo/send-clearing-file.sh 2026-12-22 --drop-one --add-fake --wrong-amount
```
(`jq` et `sha256sum` requis.) Chaque option crée un type d'écart précis.

## Points à valider

* **Jour comptable** : l'émetteur découpe par sa propre date d'écriture (UTC), le fichier par la date des opérations du switch. Une opération à cheval sur minuit apparaîtra comme écart sur deux jours. À convenir avec B (heure limite du fichier).
* **Plusieurs lots pour un même jour** : acceptés (lot correctif) ; chaque lot est comparé au journal complet du jour.
* **Remboursements partiels** : comparés par somme ; le contrat n'a pas d'identifiant de remboursement dans le fichier.
* **Fichier trop volumineux** : limite 20 Mo ; une journée de test en fait quelques Ko.

## Tests

Sans Spring : `ReconcilerTest` (tous les types d'écart, remboursements partiels, doublons), `ClearingCsvParserTest` (BOM, numéro complet refusé et non répété, montant décimal, date non UTC, UTF-8 invalide).
Avec base H2 (mode PostgreSQL, mêmes migrations) et émetteur simulé : `ClearingFlowIT` (jour sans écart, transaction manquante d'un côté, rejeu, conflit, empreinte, totaux faux, numéro de carte complet, panne de l'émetteur puis reprise, lot bloqué, relance sans doublon, envoi simultané du même lot) et `ApiIT` (jeton interne, 202/200/409/400, accès agents, 403 pour un client, clôture d'un écart).
