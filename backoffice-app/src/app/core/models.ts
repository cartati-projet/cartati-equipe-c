// Types alignés sur les API de user-service, issuer-service, switch-service, clearing-service et reconciliation-service.
// Tous les montants sont des ENTIERS en centimes. On ne manipule jamais de décimaux pour l'argent.

export type Role = 'ADMIN' | 'AGENT' | 'CLIENT' | 'MERCHANT';
export type UserStatus = 'ACTIVE' | 'BLOCKED';
export type CardType = 'CLASSIC' | 'PREPAID' | 'VIRTUAL';
export type CardStatus = 'INACTIVE' | 'ACTIVE' | 'BLOCKED' | 'EXPIRED' | 'CLOSED';
export type AccountKind = 'MAIN' | 'PREPAID';
export type LedgerType = 'DEPOSIT' | 'TOPUP' | 'HOLD' | 'RELEASE' | 'CAPTURE' | 'REFUND';

export interface LoginResponse {
  userId: string;
  role: Role;
  passwordChangeRequired: boolean;
  token: string;
  expiresInSeconds: number;
}

/** Erreur RFC 7807 renvoyée par les services, avec un champ « code » stable. */
export interface ProblemBody {
  code?: string;
  detail?: string;
  errors?: Record<string, string>;
}

/** Pagination d'issuer-service et de reconciliation-service. */
export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
}

/** Pagination de user-service (Spring Data). */
export interface SpringPage<T> {
  content: T[];
  number: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

// ---------------------------------------------------------------- utilisateurs (socle)
export interface User {
  id: string;
  phoneNumber: string;
  firstName: string;
  lastName: string;
  email: string | null;
  role: Role;
  status: UserStatus;
  mustChangePassword: boolean;
  createdAt: string;
}

export interface CreateUserRequest {
  phoneNumber: string;
  firstName: string;
  lastName: string;
  email: string;
  nationalId: string;
  role: Role;
}

export interface CreatedUser {
  user: User;
  temporaryPassword: string;
}

// ---------------------------------------------------------------- banque émettrice
export interface Holder {
  id: string;
  userId: string;
  fullName: string;
}

export interface Account {
  id: string;
  holderId: string;
  kind: AccountKind;
  currency: string;
  balanceCents: number;
  reservedCents: number;
  availableCents: number;
}

export interface Limits {
  perTxCents: number;
  dailyCents: number;
  monthlyCents: number;
  perTxCeilingCents: number;
  dailyCeilingCents: number;
  monthlyCeilingCents: number;
}

export interface Card {
  id: string;
  type: CardType;
  status: CardStatus;
  maskedNumber: string;
  expiryMonth: number;
  expiryYear: number;
  validUntil: string | null;
  holderId: string;
  accountId: string;
  parentCardId: string | null;
  singleUse: boolean;
  maxAmountCents: number | null;
  limits: Limits | null;
  walletActive: boolean;
}

/** Réponse à la création d'une carte : numéro complet et CVV ne sont donnés qu'ici, une seule fois. */
export interface CardCreated {
  card: Card;
  number: string;
  cvv: string;
}

export interface CreateCardRequest {
  type: 'CLASSIC' | 'PREPAID';
  accountId?: string;
  holderId?: string;
  initialTopUpCents?: number;
}

export interface UpdateLimitsRequest {
  perTxCents: number;
  dailyCents: number;
  monthlyCents: number;
  perTxCeilingCents?: number;
  dailyCeilingCents?: number;
  monthlyCeilingCents?: number;
}

export interface LedgerEntry {
  id: string;
  type: LedgerType;
  amountCents: number;
  balanceDeltaCents: number;
  reservedDeltaCents: number;
  transactionId: string | null;
  createdAt: string;
}

export interface Integrity {
  accountId: string;
  balanceCents: number;
  ledgerBalanceCents: number;
  reservedCents: number;
  ledgerReservedCents: number;
  consistent: boolean;
}

// ---------------------------------------------------------------- switch (équipe B)
export type SwitchStatus = 'EN_ATTENTE' | 'AUTORISEE' | 'REFUSEE' | 'ANNULEE' | 'CAPTUREE' | 'REMBOURSEE';
export type FaultMode = 'NONE' | 'SLOW' | 'UNAVAILABLE' | 'LOST_RESPONSE' | 'DUPLICATE';

export interface JournalEntry {
  transactionId: string;
  step: string;
  status: SwitchStatus | null;
  detail: string | null;
  durationMs: number;
  at: string;
}

export interface FaultSetting {
  mode: FaultMode;
  delayMs: number;
}

// ---------------------------------------------------------------- compensation (équipe B)
export type ClearingStatus = 'CREATED' | 'SENT' | 'FAILED';

export interface ClearingBatch {
  batchId: string;
  businessDate: string;
  itemCount: number;
  captureTotalCents: number;
  refundTotalCents: number;
  sha256: string;
  status: ClearingStatus;
  generatedAt: string;
  sentAt: string | null;
  attempts: number;
  lastError: string | null;
}

// ---------------------------------------------------------------- réconciliation (équipe C)
export type ReconBatchStatus = 'RECEIVED' | 'RECONCILING' | 'RECONCILED' | 'FAILED';
export type DiscrepancyStatus = 'OPEN' | 'RESOLVED' | 'AUTO_CLEARED';
export type DiscrepancyKind =
  | 'MISSING_AT_ISSUER'
  | 'MISSING_IN_CLEARING'
  | 'AMOUNT_MISMATCH'
  | 'ATTRIBUTE_MISMATCH'
  | 'DUPLICATE_IN_CLEARING'
  | 'DUPLICATE_AT_ISSUER';

export interface ReconBatch {
  batchId: string;
  businessDate: string;
  itemCount: number;
  captureTotalCents: number;
  refundTotalCents: number;
  status: ReconBatchStatus;
  attempts: number;
  failureReason: string | null;
  receivedAt: string;
  reconciledAt: string | null;
  openDiscrepancies: number;
}

export interface ReconRun {
  id: string;
  batchId: string;
  startedAt: string;
  finishedAt: string | null;
  clearingOperations: number;
  issuerOperations: number;
  matchedOperations: number;
  discrepancies: number;
  clearingCaptureCents: number;
  issuerCaptureCents: number;
  captureDifferenceCents: number;
  clearingRefundCents: number;
  issuerRefundCents: number;
  refundDifferenceCents: number;
}

export interface Discrepancy {
  id: string;
  batchId: string;
  businessDate: string;
  transactionId: string;
  type: 'CAPTURE' | 'REFUND';
  kind: DiscrepancyKind;
  clearingAmountCents: number | null;
  issuerAmountCents: number | null;
  detail: string | null;
  status: DiscrepancyStatus;
  createdAt: string;
  resolvedAt: string | null;
  resolvedBy: string | null;
  resolutionNote: string | null;
}
