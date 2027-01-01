import { decodeJwt, isExpired } from './jwt';

function token(payload: object): string {
  const b64 = (o: object) => btoa(JSON.stringify(o)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `${b64({ alg: 'HS256' })}.${b64(payload)}.signature`;
}

describe('jwt', () => {
  it('reads the payload', () => {
    expect(decodeJwt(token({ sub: 'u1', role: 'CLIENT', exp: 123 }))).toEqual({ sub: 'u1', role: 'CLIENT', exp: 123 });
  });

  it('refuses malformed tokens', () => {
    expect(decodeJwt('abc')).toBeNull();
    expect(decodeJwt('a.b.c')).toBeNull();
    expect(isExpired('not-a-token')).toBe(true);
  });

  it('detects expiry, with a small safety margin', () => {
    const now = 1_700_000_000_000;
    expect(isExpired(token({ exp: now / 1000 + 600 }), now)).toBe(false);
    expect(isExpired(token({ exp: now / 1000 - 1 }), now)).toBe(true);
    expect(isExpired(token({ exp: now / 1000 + 2 }), now)).toBe(true); // moins de 5 s restantes
    expect(isExpired(token({}), now)).toBe(true); // pas de date d'expiration : on refuse
  });
});
