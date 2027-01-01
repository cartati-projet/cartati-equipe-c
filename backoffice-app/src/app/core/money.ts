/** Affichage d'un montant en centimes : 12550 -> « 125,50 MAD ». Pour l'affichage seulement, jamais pour calculer. */
export function formatMoney(cents: number, currency = 'MAD'): string {
  const sign = cents < 0 ? '-' : '';
  const abs = Math.abs(cents);
  const units = Math.floor(abs / 100);
  const rest = String(abs % 100).padStart(2, '0');
  const grouped = String(units).replace(/\B(?=(\d{3})+(?!\d))/g, '\u202f');
  return `${sign}${grouped},${rest}\u00a0${currency}`;
}

/** Version courte pour les champs de saisie : 12550 -> « 125,50 ». */
export function centsToInput(cents: number): string {
  return `${Math.floor(cents / 100)},${String(cents % 100).padStart(2, '0')}`;
}

/**
 * Convertit une saisie (« 125 », « 125,5 », « 125.50 ») en centimes ENTIERS, sans passer par un décimal flottant
 * (0.1 + 0.2 ne vaut pas 0.3 en JavaScript). Renvoie null si la saisie n'est pas un montant valide.
 */
export function parseMoneyToCents(input: string): number | null {
  const text = input.trim().replace(/\s/g, '');
  const match = /^(\d{1,9})(?:[.,](\d{1,2}))?$/.exec(text);
  if (!match) {
    return null;
  }
  const units = Number(match[1]);
  const fraction = Number((match[2] ?? '').padEnd(2, '0'));
  return units * 100 + fraction;
}

/** Numéro de carte complet en groupes de 4 : 4000000000000002 -> « 4000 0000 0000 0002 ». */
export function groupCardNumber(number: string): string {
  return number.replace(/(.{4})/g, '$1 ').trim();
}

/** Numéro masqué en groupes de 4 : 400000******0002 -> « 4000 00** **** 0002 ». */
export function groupMasked(masked: string): string {
  return groupCardNumber(masked);
}
