// Types alignés sur l'API de issuer-service (/api/issuer/**) et de user-service (/api/auth/**).
// Tous les montants sont des ENTIERS en centimes. On ne manipule jamais de décimaux pour l'argent.

export type CardType = 'CLASSIC' | 'PREPAID' | 'VIRTUAL';
export type CardStatus = 'INACTIVE' | 'ACTIVE' | 'BLOCKED' | 'EXPIRED' | 'CLOSED';
export type AccountKind = 'MAIN' | 'PREPAID';
export type LedgerType = 'DEPOSIT' | 'TOPUP' | 'HOLD' | 'RELEASE' | 'CAPTURE' | 'REFUND';
export type Role = 'CLIENT' | 'AGENT' | 'ADMIN';

export interface LoginResponse {
  userId: string;
  role: Role;
  passwordChangeRequired: boolean;
  token: string;
  expiresInSeconds: number;
}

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

/** Réponse à « ajouter au portefeuille » : le jeton n'est donné qu'une fois, il sert à fabriquer le QR code. */
export interface WalletEnrollment {
  card: Card;
  walletToken: string;
}

export interface Card {
  id: string;
  type: CardType;
  status: CardStatus;
  /** Toujours masqué : 6 premiers et 4 derniers chiffres. */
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

/** Réponse à la création d'une carte : le seul moment où le numéro complet et le CVV existent. */
export interface CardCreated {
  card: Card;
  number: string;
  cvv: string;
}

export interface CreateVirtualCardRequest {
  type: 'VIRTUAL';
  parentCardId: string;
  validUntil: string;
  maxAmountCents: number;
  singleUse: boolean;
}

export interface UpdateLimitsRequest {
  perTxCents: number;
  dailyCents: number;
  monthlyCents: number;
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

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
}

/** Équivalent du SMS reçu pour un paiement en ligne. Le code est secret : jamais journalisé. */
export interface OtpMessage {
  transactionId: string;
  cardMasked: string;
  amountCents: number;
  currency: string;
  code: string;
  expiresAt: string;
}

/** Erreur RFC 7807 renvoyée par les services, avec un champ « code » stable. */
export interface ProblemBody {
  code?: string;
  detail?: string;
  errors?: Record<string, string>;
}
