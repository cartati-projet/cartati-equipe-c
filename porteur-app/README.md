# Application porteur (Angular) — Équipe C

Espace web (responsive, utilisable sur mobile) du porteur de carte : solde, opérations, blocage, plafonds, cartes virtuelles, portefeuille, codes de confirmation. Angular 22, composants autonomes, signaux, formulaires réactifs, sans bibliothèque d'UI.

## Lancer
```bash
npm ci
npm start            # http://localhost:4200 ; /api est relayé vers la passerelle http://localhost:8080
npm test             # Vitest + jsdom (27 tests)
npm run build        # production -> dist/
```
Avec Docker : `docker compose up -d --build` à la racine, puis http://localhost:4200 (nginx relaie `/api/` vers `gateway-service`).

## Écrans
| Route | Contenu |
|---|---|
| `/login` | connexion téléphone + mot de passe |
| `/change-password` | changement obligatoire du mot de passe provisoire |
| `/` | comptes (solde, réservé, disponible) et cartes |
| `/cartes/:id` | activation, opposition (confirmation), plafonds, recharge prépayée, portefeuille (QR code du jeton, affiché une seule fois), dernières opérations |
| `/cartes-virtuelles/nouvelle` | création d'une carte virtuelle ; numéro complet et CVV affichés **une seule fois** puis effacés de la mémoire |
| `/operations` | historique paginé par compte |
| `/messages` | codes de confirmation 3-D Secure (rafraîchis toutes les 4 s) avec compte à rebours |

## Choix de sécurité
- Jeton JWT en `sessionStorage` (jamais `localStorage`), envoyé uniquement vers `/api/`, jamais vers `/api/auth/login`.
- Un 401 déconnecte ; un 403 `PASSWORD_CHANGE_REQUIRED` renvoie vers le changement de mot de passe.
- Seul un rôle `CLIENT` accède au portail (le contrôle réel reste côté serveur).
- Montants : entiers en centimes partout, saisie analysée par expression régulière (aucun flottant).
- Numéro complet, CVV et codes OTP : jamais écrits dans les logs, le stockage ou l'URL.
- Messages d'erreur en français, sans détail technique des erreurs 5xx.
- nginx : CSP stricte, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy: no-referrer`, conteneur non-root.

## Limites connues
- Non testée contre le vrai backend (le backend Java n'a pas pu être compilé dans l'environnement de rédaction) : les chemins et formes JSON suivent le contrat `/api/issuer/**` ; à vérifier au premier lancement.
- Pas de version Ionic/Capacitor : l'interface est responsive.
- Le portail n'a pas d'écrans agent/administrateur (hors périmètre porteur).
