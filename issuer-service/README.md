# issuer-service (Équipe C – banque émettrice)

Port **8084**, base `issuer_db`, route gateway `/api/issuer/**`. Contrats : `switch-issuer`, `reconciliation-issuer`, `issuer-user`.

> **État** : le code a été écrit sans pouvoir être compilé ni exécuté (accès à Maven Central bloqué dans l'environnement de rédaction).
> Première chose à faire : `mvn -pl issuer-service -am test`, puis corriger ce qui casse. Lisez le code : à la soutenance, chacun doit pouvoir l'expliquer.

## Lancer

Toute la plateforme d'un coup (socle + équipe C) : `cp .env.example .env`, remplir `.env`, puis `docker compose up -d --build` à la racine. La gateway est sur `http://localhost:8080`.
Version développement, avec Maven :

```bash
docker compose up -d postgres            # crée aussi issuer_db (infra/postgres-init)
export DB_PASSWORD=... JWT_SECRET=... INTERNAL_API_TOKEN=$(openssl rand -base64 32)
export CARD_ENCRYPTION_KEY=$(openssl rand -base64 32) CARD_HMAC_KEY=$(openssl rand -base64 32)
export ISSUER_SEED_ENABLED=true ISSUER_SEED_CLIENT_USER_ID=<id d'un CLIENT du socle>   # démo seulement
mvn -pl issuer-service spring-boot:run
```

`JWT_SECRET` et `INTERNAL_API_TOKEN` doivent être identiques à ceux de user-service / gateway. Aucun secret n'est dans le code.
Swagger : `/swagger-ui.html` (API porteur/agent). Les appels `/internal/**` exigent l'en-tête `X-Internal-Token`.

## Modèle

Porteur (`holder`, lié à un CLIENT du socle) → comptes (`MAIN`, `PREPAID`) → cartes. Solde en centimes avec `balance`, `reserved`, `available = balance − reserved`.
Chaque mouvement écrit une ligne du **journal** (`ledger_entry`) : `solde = somme du journal` (contrôle : `GET /api/issuer/accounts/{id}/integrity`).

| Type | Création | Particularités |
|---|---|---|
| CLASSIC | agent, sur un compte MAIN, créée INACTIVE → `activate` | |
| PREPAID | agent, compte PREPAID propre, rechargé depuis MAIN (`topup`) | refus SOLDE_INSUFFISANT sur son propre solde |
| VIRTUAL | porteur ou agent, carte mère active, ≤ 7 jours, `maxAmountCents`, `singleUse` | active tout de suite ; `singleUse` fermée après capture ; bloquée si la mère l'est |
| Portefeuille (bonus) | `POST /cards/{id}/wallet` | confie la carte au coffre du switch (`POST /internal/wallet-tokens`) et rend `{card, walletToken}` : **le jeton n'est donné qu'une fois** (QR code). Switch injoignable : 503 et portefeuille non activé. `DELETE` retire la carte (paiements WALLET refusés aussitôt) puis révoque les jetons. Variable `SWITCH_SERVICE_URL`. |

Numéro : BIN (6, `CARD_BIN`) + séquence en base (9) + Luhn. Le numéro complet et le CVV ne sont donnés qu'**une fois**, à la création. Stockage : empreinte HMAC + chiffrement AES-GCM ; CVV recalculé (jamais stocké) ; OTP stocké haché.

## Décision d'autorisation (ordre)

idempotence (clé primaire = `transactionId`, empreinte de la demande) → carte connue + CVV/date → état → expiration à la seconde (`>=`) → carte mère → plafonds (par opération, jour, mois) → OTP si `ONLINE` → solde sous **verrou du compte** → réservation + journal.

| Situation | Réponse |
|---|---|
| PAN inconnu | REFUSEE `CARTE_BLOQUEE` |
| CVV ou date fausse, ou CVV absent hors canal `WALLET` | REFUSEE `SUSPICION_FRAUDE` (on ne dit pas lequel) |
| WALLET (le switch remplace le jeton par la carte, sans CVV), portefeuille actif | accepté : le CVV n'est pas exigé pour ce canal seulement |
| bloquée / inactive / fermée | REFUSEE `CARTE_BLOQUEE` |
| expirée | REFUSEE `CARTE_EXPIREE` |
| plafond | REFUSEE `PLAFOND_DEPASSE` |
| solde | REFUSEE `SOLDE_INSUFFISANT` |
| OTP faux (un seul essai) ou expiré | REFUSEE `OTP_INVALIDE` |
| WALLET sans jeton actif | REFUSEE `SUSPICION_FRAUDE` |

Les refus sont des **HTTP 200** avec `status=REFUSEE` (contrat). Seuls les 7 codes du cahier des charges existent.

## Points à signaler à l'enseignant / aux autres équipes

* **OTP** : un seul essai, conforme au contrat : un code faux refuse tout de suite la transaction (`REFUSEE`, `OTP_INVALIDE`).
* **Le code OTP** est lu par le porteur via `GET /api/issuer/me/otp-messages` (simule le SMS, jamais écrit dans les logs).
* **Aucun événement RabbitMQ** n'est publié par l'émetteur : `payment-status-changed` vient de l'acquéreur, `switch-transaction-journaled` du switch.
* **Reversal avant autorisation** : une ligne « tombstone » ANNULEE est créée ; l'autorisation tardive reçoit ANNULEE et ne réserve rien.
* **JWT** : le rôle est lu dans le jeton ; un utilisateur bloqué garde l'accès jusqu'à l'expiration du jeton (30 min).
* **BIN** à convenir avec B (table `bin_routes` du switch).
* **Remboursement** : crédite le compte d'origine même si la carte a expiré ; limité au montant capturé (`REFUND_EXCEEDS_CAPTURED`).
* Montant décimal (`10.5`) → 400 (`accept-float-as-int: false`).

## Tests (`mvn -pl issuer-service test`)

H2 en mode PostgreSQL avec les mêmes migrations Flyway. Couvrent : Luhn, paiement/capture/rejeu, même transaction deux fois, conflit d'idempotence, reversal (y compris avant l'autorisation), remboursement idempotent et plafonné, plafond, OTP (bon code, code faux refusé aussitôt), expiration à la seconde (11:59:59 / 12:00:00 / 12:00:01), remboursement après expiration, carte virtuelle à usage unique, prépayée, **deux paiements simultanés sur un solde qui n'en couvre qu'un**, même transaction envoyée 6 fois en parallèle, jeton interne, JWT et rôles, numéro jamais exposé, montant décimal.
Si un test échoue, **ne l'assouplissez pas** : trouvez pourquoi.

## Cartes de test (si `ISSUER_SEED_ENABLED=true`)

`GET /api/issuer/dev/test-cards` (agent/admin) liste les 8 cartes : OK, POOR (solde faible), EXPIRED, BLOCKED, LIMIT, OTP, PREPAID, VIRTUAL.
