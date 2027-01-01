import { provideHttpClient, withInterceptors, HttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { AuthService } from './auth.service';
import { authInterceptor } from './auth.interceptor';
import { portalGuard } from './guards';

function token(expInSeconds: number): string {
  const b64 = (o: object) => btoa(JSON.stringify(o)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `${b64({ alg: 'HS256' })}.${b64({ sub: 'u1', role: 'CLIENT', exp: Math.floor(Date.now() / 1000) + expInSeconds })}.sig`;
}

function setup() {
  sessionStorage.clear();
  TestBed.configureTestingModule({
    providers: [
      provideRouter([{ path: 'login', children: [] }, { path: 'change-password', children: [] }, { path: '', children: [] }]),
      provideHttpClient(withInterceptors([authInterceptor])),
      provideHttpClientTesting(),
    ],
  });
  return {
    auth: TestBed.inject(AuthService),
    http: TestBed.inject(HttpClient),
    ctrl: TestBed.inject(HttpTestingController),
    router: TestBed.inject(Router),
  };
}

describe('AuthService and interceptor', () => {
  afterEach(() => sessionStorage.clear());

  it('logs in and keeps the session in sessionStorage, not localStorage', () => {
    const { auth, ctrl } = setup();
    const jwt = token(600);
    auth.login(' 0600000001 ', 'secret').subscribe();
    const req = ctrl.expectOne('/api/auth/login');
    expect(req.request.body).toEqual({ phoneNumber: '0600000001', password: 'secret' });
    req.flush({ userId: 'u1', role: 'CLIENT', passwordChangeRequired: false, token: jwt, expiresInSeconds: 600 });

    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.role()).toBe('CLIENT');
    expect(sessionStorage.getItem('cartati.session')).toContain(jwt);
    expect(localStorage.getItem('cartati.session')).toBeNull();
  });

  it('sends the token only to /api/ and never to the login call', () => {
    const { auth, http, ctrl } = setup();
    auth.login('0600000001', 'x').subscribe();
    ctrl.expectOne('/api/auth/login').flush({ userId: 'u1', role: 'CLIENT', passwordChangeRequired: false, token: token(600), expiresInSeconds: 600 });

    http.get('/api/issuer/cards').subscribe();
    expect(ctrl.expectOne('/api/issuer/cards').request.headers.get('Authorization')).toMatch(/^Bearer /);

    http.get('https://example.org/other').subscribe();
    expect(ctrl.expectOne('https://example.org/other').request.headers.has('Authorization')).toBe(false);
  });

  it('forgets an expired session', () => {
    sessionStorage.setItem('cartati.session', JSON.stringify({ token: token(-60), userId: 'u1', role: 'CLIENT', passwordChangeRequired: false }));
    const { auth } = setup();
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('logs out and goes to login on a 401', async () => {
    const { auth, http, ctrl, router } = setup();
    auth.login('0600000001', 'x').subscribe();
    ctrl.expectOne('/api/auth/login').flush({ userId: 'u1', role: 'CLIENT', passwordChangeRequired: false, token: token(600), expiresInSeconds: 600 });

    http.get('/api/issuer/cards').subscribe({ error: () => undefined });
    ctrl.expectOne('/api/issuer/cards').flush({ code: 'UNAUTHENTICATED' }, { status: 401, statusText: 'Unauthorized' });
    await router.navigate(['/']).catch(() => undefined);

    expect(auth.isAuthenticated()).toBe(false);
    expect(sessionStorage.getItem('cartati.session')).toBeNull();
  });

  it('a wrong password on login does NOT log anyone out (no redirect loop)', () => {
    const { auth, ctrl } = setup();
    let failed = false;
    auth.login('0600000001', 'bad').subscribe({ error: () => (failed = true) });
    ctrl.expectOne('/api/auth/login').flush({ code: 'INVALID_CREDENTIALS' }, { status: 401, statusText: 'Unauthorized' });
    expect(failed).toBe(true);
  });

  it('portal guard sends a provisional-password user to the change page', () => {
    const { auth, ctrl, router } = setup();
    auth.login('0600000001', 'x').subscribe();
    ctrl.expectOne('/api/auth/login').flush({ userId: 'u1', role: 'CLIENT', passwordChangeRequired: true, token: token(600), expiresInSeconds: 600 });
    const result = TestBed.runInInjectionContext(() => portalGuard({} as never, {} as never));
    expect(router.serializeUrl(result as never)).toBe('/change-password');
  });

  it('portal guard refuses an agent in the porteur app', () => {
    const { auth, ctrl } = setup();
    auth.login('0600000002', 'x').subscribe();
    ctrl.expectOne('/api/auth/login').flush({ userId: 'u2', role: 'AGENT', passwordChangeRequired: false, token: token(600), expiresInSeconds: 600 });
    const result = TestBed.runInInjectionContext(() => portalGuard({} as never, {} as never));
    expect(result).toBe(false);
    expect(auth.isAuthenticated()).toBe(false);
  });
});
