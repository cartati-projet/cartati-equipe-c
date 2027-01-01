import { CardStatus, CardType, ClearingStatus, DiscrepancyKind, DiscrepancyStatus, FaultMode, LedgerType, ReconBatchStatus, Role, SwitchStatus } from './models';

export const ROLE_LABEL: Record<Role, string> = {
  ADMIN: 'Administrateur',
  AGENT: 'Agent',
  CLIENT: 'Client',
  MERCHANT: 'Commerçant',
};

export const CARD_TYPE_LABEL: Record<CardType, string> = {
  CLASSIC: 'Carte classique',
  PREPAID: 'Carte prépayée',
  VIRTUAL: 'Carte virtuelle',
};

export const CARD_STATUS_LABEL: Record<CardStatus, string> = {
  INACTIVE: 'Inactive',
  ACTIVE: 'Active',
  BLOCKED: 'Bloquée',
  EXPIRED: 'Expirée',
  CLOSED: 'Fermée',
};

export const LEDGER_LABEL: Record<LedgerType, string> = {
  DEPOSIT: 'Dépôt',
  TOPUP: 'Recharge',
  HOLD: 'Réservation',
  RELEASE: 'Libération',
  CAPTURE: 'Débit',
  REFUND: 'Remboursement',
};

export const SWITCH_STATUS_LABEL: Record<SwitchStatus, string> = {
  EN_ATTENTE: 'En attente',
  AUTORISEE: 'Autorisée',
  REFUSEE: 'Refusée',
  ANNULEE: 'Annulée',
  CAPTUREE: 'Capturée',
  REMBOURSEE: 'Remboursée',
};

export const FAULT_LABEL: Record<FaultMode, string> = {
  NONE: 'Aucune panne',
  SLOW: 'Banque lente',
  UNAVAILABLE: 'Banque indisponible',
  LOST_RESPONSE: 'Réponse perdue',
  DUPLICATE: 'Message dupliqué',
};

export const CLEARING_STATUS_LABEL: Record<ClearingStatus, string> = {
  CREATED: 'Généré',
  SENT: 'Envoyé à l’émetteur',
  FAILED: 'Échec d’envoi',
};

export const RECON_STATUS_LABEL: Record<ReconBatchStatus, string> = {
  RECEIVED: 'Reçu',
  RECONCILING: 'En cours',
  RECONCILED: 'Réconcilié',
  FAILED: 'Échec',
};

export const DISCREPANCY_STATUS_LABEL: Record<DiscrepancyStatus, string> = {
  OPEN: 'Ouvert',
  RESOLVED: 'Clos',
  AUTO_CLEARED: 'Disparu (auto)',
};

export const DISCREPANCY_KIND_LABEL: Record<DiscrepancyKind, string> = {
  MISSING_AT_ISSUER: 'Absent chez l’émetteur',
  MISSING_IN_CLEARING: 'Absent du fichier de compensation',
  AMOUNT_MISMATCH: 'Montants différents',
  ATTRIBUTE_MISMATCH: 'Attributs différents',
  DUPLICATE_IN_CLEARING: 'Doublon dans la compensation',
  DUPLICATE_AT_ISSUER: 'Doublon chez l’émetteur',
};

/** Date et heure lisibles (fuseau du navigateur) à partir d'un horodatage ISO 8601. */
export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) {
    return '—';
  }
  const date = new Date(iso);
  return Number.isNaN(date.getTime())
    ? '—'
    : date.toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'medium' });
}
