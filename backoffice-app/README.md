# backoffice-app — back-office du personnel

Application Angular réservée aux **agents** et aux **administrateurs** de la banque. Elle remplace les appels `curl` et PowerShell par des écrans, et appelle exactement les mêmes API, **toujours par la passerelle** (`/api/...`). Le cahier des charges ne demande pas ce front : c'est un confort pour la démonstration.

Lancement : `npm ci && npm start` (port **4202**, la passerelle doit tourner sur 8080), ou `docker compose -f docker-compose.full.yml up -d --build backoffice-app` depuis la racine du projet complet.

## Qui voit quoi

| Écran | Agent | Administrateur | API appelées |
|---|---|---|---|
| Porteurs et cartes (liste, fiche, dépôt, intégrité, journal, activer / bloquer / débloquer, plafonds, recharge, émission) | oui | oui | `/api/issuer/holders`, `/accounts`, `/cards` |
| Nouveau client (utilisateur + porteur + compte + carte activée) | oui | oui | `/api/users`, `/api/issuer/*` |
| Utilisateurs (liste, création de tout rôle, blocage) | non | oui | `/api/users` |
| Switch : journal d'une transaction | oui | oui | `/api/switch/admin/journal/{id}` |
| Switch : mode panne | non | oui | `/api/switch/admin/fault-mode` |
| Compensation : lister les lots | oui | oui | `GET /api/clearing/batches` |
| Compensation : générer un lot, télécharger le fichier | non | oui | `POST /api/clearing/batches`, `.../{id}/file` |
| Réconciliation : lots, comparaisons, écarts, clore un écart | oui | oui | `/api/reconciliation/*` |

Les droits ne sont **pas** décidés par cette application : chaque service vérifie le jeton JWT et le rôle. Un écran masqué pour un rôle n'est qu'un confort ; un appel refusé affiche « action non autorisée ».

## Choix de conception

- **Connexion** : numéro de téléphone et mot de passe, comme les autres applications. Les clients et les commerçants sont refusés. Un mot de passe provisoire oblige à le changer avant tout.
- **Jeton** : gardé dans `sessionStorage` seulement (il disparaît à la fermeture de l'onglet), envoyé uniquement vers `/api/`.
- **Argent** : tous les montants sont des **entiers en centimes** ; la saisie « 125,50 » est convertie sans décimal flottant.
- **Numéro de carte, CVV, mot de passe provisoire** : affichés une seule fois, à la création, puis jamais relus. Rien de tout cela n'est écrit dans la console ni stocké.
- **Nouveau client** : enchaîne quatre appels. Si l'un échoue, « Reprendre » repart de l'étape en échec sans recréer ce qui existe déjà (pas de doublon d'utilisateur).
- **Les lecteurs d'API manquants** : la liste des porteurs n'existait pas côté émetteur ; elle a été ajoutée (`GET /api/issuer/holders`, personnel seulement, `?userId=` pour un porteur précis).

## Tests et build

```bash
npm ci
npx ng test --watch=false      # 28 tests (jeton, rôles, erreurs, montants, écrans clés)
npx ng build --configuration production
```
