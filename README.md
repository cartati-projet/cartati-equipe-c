# CARTATI, équipe C : banque émettrice

Dépôt de l'équipe C : `issuer-service` (cartes, comptes, autorisation, OTP), `reconciliation-service` (réconciliation de la compensation) et `porteur-app` (application Angular du porteur).
`discovery-service` est une copie du socle, pour le développement local seulement.

| Dossier | Contenu |
|---|---|
| `issuer-service/`, `reconciliation-service/` | services Spring Boot (chacun a son README) |
| `porteur-app/` | application porteur (Angular), voir son README |
| `contrats/` | test de contrat JSON switch <-> issuer ; les contrats OpenAPI complets sont dans le dépôt des contrats |
| `integration/gateway-routes.yml` | routes à ajouter à la passerelle commune |
| (dans le dépôt du socle) | `user-service` : rôle `MERCHANT` et `/internal/users/{id}` sont déjà intégrés au socle |
| `CICD.md`, `.github/workflows/ci.yml`, `.github/workflows/cd.yml` | CI et CD |

## Lancer
```bash
cp .env.example .env     # remplir (voir les commentaires)
docker compose up -d --build
```
Ce compose lance PostgreSQL, Eureka, `issuer-service`, `reconciliation-service` et l'application porteur (`http://localhost:4200`).
La passerelle, `user-service` et les autres équipes sont dans leurs propres dépôts : sans eux, pas de connexion dans l'application porteur, et l'émetteur se teste directement avec ses routes `/internal/**` (voir `issuer-service/README.md`).
Pour brancher ce dépôt sur l'environnement commun : mêmes `JWT_SECRET` et `INTERNAL_API_TOKEN` que les autres équipes, même Eureka.

## Vérification
* **Backend (Java / Spring Boot)** : lancer la compilation et les tests avec `mvn -B verify`.
* **Frontend (Angular)** : compilation avec `npm run build` et exécution des 27 tests unitaires avec `npm test`.

## Configuration inter-équipes
* **BIN des cartes** : `400000` par défaut (`CARD_BIN`).
* **OTP 3D Secure** : un seul essai autorisé par défi.
* **Portefeuille mobile** : jeton géré côté switch (voir `contrats/README.md`).
* **Passerelle commune** : hébergée dans l'environnement d'intégration partagé.