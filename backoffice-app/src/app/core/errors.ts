import { HttpErrorResponse } from '@angular/common/http';
import { ProblemBody } from './models';

const MESSAGES: Record<string, string> = {
  UNAUTHENTICATED: 'Votre session a expiré. Reconnectez-vous.',
  FORBIDDEN: "Cette action n'est pas autorisée pour votre profil.",
  FORBIDDEN_OPERATION: "Cette action n'est pas autorisée pour votre profil.",
  PASSWORD_CHANGE_REQUIRED: 'Vous devez changer votre mot de passe avant de continuer.',
  INVALID_CREDENTIALS: 'Numéro de téléphone ou mot de passe incorrect.',
  ACCOUNT_BLOCKED: 'Ce compte est bloqué après plusieurs échecs de connexion.',
  INVALID_PASSWORD_CHANGE: "Le mot de passe actuel est incorrect, ou le nouveau est identique à l'ancien.",
  MALFORMED_REQUEST: 'La demande est illisible.',
  VALIDATION_ERROR: 'Certaines informations sont invalides. Vérifiez la saisie.',
  USER_ALREADY_EXISTS: 'Un utilisateur existe déjà avec ce numéro de téléphone ou cette CIN.',
  USER_NOT_FOUND: 'Utilisateur introuvable.',
  USER_NOT_ELIGIBLE: "L'utilisateur doit être un client actif pour devenir porteur.",
  HOLDER_NOT_FOUND: 'Porteur introuvable.',
  HOLDER_ALREADY_EXISTS: 'Cet utilisateur est déjà porteur.',
  CARD_NOT_FOUND: 'Carte introuvable.',
  ACCOUNT_NOT_FOUND: 'Compte introuvable.',
  INVALID_ACCOUNT: 'Compte invalide pour cette opération.',
  NO_MAIN_ACCOUNT: "Le porteur n'a pas de compte principal.",
  INVALID_CARD_STATE: "Cette action n'est pas possible dans l'état actuel de la carte.",
  PARENT_CARD_NOT_ACTIVE: 'La carte mère doit être une carte active (non virtuelle).',
  NOT_PREPAID: 'Seule une carte prépayée peut être rechargée.',
  INSUFFICIENT_FUNDS: 'Solde disponible insuffisant.',
  LIMIT_ABOVE_CEILING: 'Un plafond dépasse le maximum autorisé par la banque.',
  INVALID_LIMITS: 'Il faut : par opération ≤ par jour ≤ par mois.',
  BATCH_NOT_FOUND: 'Lot introuvable.',
  BATCH_CONFLICT: 'Un lot existe déjà pour cette date.',
  CHECKSUM_MISMATCH: "Le fichier de compensation est corrompu (empreinte différente).",
  DISCREPANCY_NOT_FOUND: 'Écart introuvable.',
  INVALID_STATE_TRANSITION: "Cette action n'est pas possible dans l'état actuel.",
  TRANSACTION_NOT_FOUND: 'Transaction introuvable.',
  SERVICE_UNAVAILABLE: 'Le service est momentanément indisponible. Réessayez dans un instant.',
  INTERNAL_ERROR: "Une erreur interne s'est produite. Réessayez plus tard.",
};

/** Traduit une erreur HTTP en message français lisible. Ne renvoie jamais le détail technique brut d'un 5xx. */
export function describeError(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) {
    return "Une erreur inattendue s'est produite.";
  }
  if (error.status === 0) {
    return 'Impossible de joindre le serveur. Vérifiez que la passerelle tourne.';
  }
  const body = (error.error ?? {}) as ProblemBody;
  if (body.code && MESSAGES[body.code]) {
    return MESSAGES[body.code];
  }
  if (error.status >= 500) {
    return MESSAGES['INTERNAL_ERROR'];
  }
  if (error.status === 401) {
    return MESSAGES['UNAUTHENTICATED'];
  }
  if (error.status === 403) {
    return MESSAGES['FORBIDDEN'];
  }
  if (error.status === 404) {
    return 'Élément introuvable.';
  }
  if (error.status === 429) {
    return 'Trop de tentatives. Patientez un instant.';
  }
  return body.detail ?? "La demande n'a pas pu être traitée.";
}

export function errorCode(error: unknown): string | null {
  if (error instanceof HttpErrorResponse) {
    return ((error.error ?? {}) as ProblemBody).code ?? null;
  }
  return null;
}
