import { HttpErrorResponse } from '@angular/common/http';
import { ProblemBody } from './models';

const MESSAGES: Record<string, string> = {
  UNAUTHENTICATED: 'Votre session a expiré. Reconnectez-vous.',
  FORBIDDEN: "Cette action n'est pas autorisée pour votre profil.",
  PASSWORD_CHANGE_REQUIRED: 'Vous devez changer votre mot de passe avant de continuer.',
  INVALID_CREDENTIALS: 'Numéro de téléphone ou mot de passe incorrect.',
  ACCOUNT_BLOCKED: 'Votre compte est bloqué après plusieurs échecs de connexion. Contactez votre agence.',
  FORBIDDEN_OPERATION: "Cette action n'est pas autorisée pour votre profil.",
  INVALID_PASSWORD_CHANGE: 'Le mot de passe actuel est incorrect, ou le nouveau est identique à l\'ancien.',
  MALFORMED_REQUEST: 'La demande est illisible.',
  VALIDATION_ERROR: 'Certaines informations sont invalides. Vérifiez votre saisie.',
  CARD_NOT_FOUND: 'Carte introuvable.',
  ACCOUNT_NOT_FOUND: 'Compte introuvable.',
  HOLDER_NOT_FOUND:
    "Aucun profil porteur n'est associé à votre compte. Rapprochez-vous de votre agence.",
  INVALID_CARD_STATE: "Cette action n'est pas possible dans l'état actuel de la carte.",
  PARENT_CARD_NOT_ACTIVE: 'La carte mère doit être une carte active (non virtuelle).',
  NOT_PREPAID: 'Seule une carte prépayée peut être rechargée.',
  INSUFFICIENT_FUNDS: 'Solde disponible insuffisant.',
  LIMIT_ABOVE_CEILING: 'Un plafond dépasse le maximum autorisé par la banque.',
  INVALID_LIMITS: 'Il faut : par opération ≤ par jour ≤ par mois.',
  SERVICE_UNAVAILABLE: 'Le service est momentanément indisponible. Réessayez dans un instant.',
  INTERNAL_ERROR: "Une erreur interne s'est produite. Réessayez plus tard.",
};

/** Traduit une erreur HTTP en message français lisible. Ne renvoie jamais le détail technique brut d'un 5xx. */
export function describeError(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) {
    return "Une erreur inattendue s'est produite.";
  }
  if (error.status === 0) {
    return 'Impossible de joindre le serveur. Vérifiez votre connexion.';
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
