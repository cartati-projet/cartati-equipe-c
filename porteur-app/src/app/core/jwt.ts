export interface JwtPayload {
  sub?: string;
  role?: string;
  exp?: number;
}

/**
 * Lit le contenu d'un JWT SANS vérifier sa signature : c'est le serveur qui fait foi.
 * Ici on ne s'en sert que pour savoir quand le jeton expire, afin de déconnecter proprement l'utilisateur.
 */
export function decodeJwt(token: string): JwtPayload | null {
  const parts = token.split('.');
  if (parts.length !== 3) {
    return null;
  }
  try {
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64 + '='.repeat((4 - (base64.length % 4)) % 4);
    const json = decodeURIComponent(
      atob(padded)
        .split('')
        .map((c) => '%' + c.charCodeAt(0).toString(16).padStart(2, '0'))
        .join(''),
    );
    return JSON.parse(json) as JwtPayload;
  } catch {
    return null;
  }
}

/** Vrai si le jeton est illisible ou expiré (avec une marge de 5 secondes). */
export function isExpired(token: string, nowMs: number = Date.now()): boolean {
  const payload = decodeJwt(token);
  if (!payload || typeof payload.exp !== 'number') {
    return true;
  }
  return payload.exp * 1000 <= nowMs + 5000;
}
