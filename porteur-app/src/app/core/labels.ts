import { AccountKind, CardStatus, CardType, LedgerEntry, LedgerType } from './models';

export const CARD_TYPE_LABEL: Record<CardType, string> = {
  CLASSIC: 'Carte classique',
  PREPAID: 'Carte prépayée',
  VIRTUAL: 'Carte virtuelle',
};

export const CARD_STATUS_LABEL: Record<CardStatus, string> = {
  INACTIVE: 'À activer',
  ACTIVE: 'Active',
  BLOCKED: 'Bloquée',
  EXPIRED: 'Expirée',
  CLOSED: 'Fermée',
};

export const ACCOUNT_KIND_LABEL: Record<AccountKind, string> = {
  MAIN: 'Compte principal',
  PREPAID: 'Compte prépayé',
};

export const LEDGER_LABEL: Record<LedgerType, string> = {
  DEPOSIT: 'Dépôt en agence',
  TOPUP: 'Recharge de carte prépayée',
  HOLD: 'Paiement autorisé (somme réservée)',
  RELEASE: 'Réservation annulée',
  CAPTURE: 'Paiement débité',
  REFUND: 'Remboursement',
};

/**
 * Effet d'une écriture sur le porteur, en centimes signés. Une réservation (HOLD) ne baisse pas encore le solde,
 * elle baisse le disponible : on affiche donc la variation du « réservé » avec un signe négatif.
 */
export function ledgerEffectCents(entry: LedgerEntry): number {
  if (entry.type === 'HOLD') {
    return -entry.reservedDeltaCents;
  }
  if (entry.type === 'RELEASE') {
    return -entry.reservedDeltaCents;
  }
  return entry.balanceDeltaCents;
}
