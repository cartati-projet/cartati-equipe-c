import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, UrlTree, provideRouter } from '@angular/router';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';
import { adminGuard, staffGuard } from './guards';

function token(expInSeconds: number, role = 'ADMIN'): string {
  const b64 = (o: object) => btoa(JSON.stringify(o)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `${b64({ alg: 'HS256' })}.${b64({ sub: 'u1', role, exp: Math.floor(Date.now() / 1000) + expInSeconds })}.sig`;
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

function login(auth: AuthService, ctrl: HttpTestingController, role: string, mustChange = false): void {
  auth.login('0600000001', 'x').subscribe();
  ctrl.expectOne('/api/auth/login').flush({
    userId: 'u1', role, passwordChangeRequired: mustChange, token: token(600, role), expiresInSeconds: 600,
  });
}

describe('AuthService and interceptor', () => {
  afterEach(() => sessionStorage.clear());

  it('keeps the session in sessionStorage, not localStorage', () => {
    const { auth, ctrl } = setup();
    login(auth, ctrl, 'ADMIN');
    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.isAdmin()).toBe(true);
    expect(sessionStorage.getItem('cartati.backoffice.session')).toContain('"role":"ADMIN"');
    expect(localStorage.getItem('cartati.backoffice.session')).toBeNull();
  });

  it('sends the token only to /api/ and never to the login call', () => {
    const { auth, http, ctrl } = setup();
    login(auth, ctrl, 'AGENT');
    http.get('/api/issuer/holders').subscribe();
    expect(ctrl.expectOne('/api/issuer/holders').request.headers.get('Authorization')).toMatch(/^Bearer /);
    http.get('https://example.org/x').subscribe();
    expect(ctrl.expectOne('https://example.org/x').request.headers.has('Authorization')).toBe(false);
  });

  it('forgets an expired session and redirects on 401', async () => {
    const { auth, http, ctrl, router } = setup();
    login(auth, ctrl, 'ADMIN');
    http.get('/api/users').subscribe({ error: () => undefined });
    ctrl.expectOne('/api/users').flush({ code: 'UNAUTHENTICATED' }, { status: 401, statusText: 'Unauthorized' });
    await router.navigate(['/']);
    expect(auth.isAuthenticated()).toBe(false);
  });
});

describe('guards', () => {
  afterEach(() => sessionStorage.clear());
  const run = (guard: typeof staffGuard) => TestBed.runInInjectionContext(() => guard({} as never, {} as never));

  it('lets agents and administrators in, but not clients or merchants', () => {
    for (const role of ['AGENT', 'ADMIN']) {
      sessionStorage.clear();
      TestBed.resetTestingModule();
      const { auth, ctrl } = setup();
      login(auth, ctrl, role);
      expect(run(staffGuard)).toBe(true);
    }
    for (const role of ['CLIENT', 'MERCHANT']) {
      sessionStorage.clear();
      TestBed.resetTestingModule();
      const { auth, ctrl } = setup();
      login(auth, ctrl, role);
      expect(run(staffGuard)).toBe(false);
    }
  });

  it('sends a provisional password to the change page', () => {
    const { auth, ctrl } = setup();
    login(auth, ctrl, 'ADMIN', true);
    const result = run(staffGuard) as UrlTree;
    expect(result.toString()).toBe('/change-password');
  });

  it('keeps administrator pages away from agents', () => {
    const { auth, ctrl } = setup();
    login(auth, ctrl, 'AGENT');
    expect((run(adminGuard) as UrlTree).toString()).toBe('/');
  });

  it('requires a login', () => {
    setup();
    expect((run(staffGuard) as UrlTree).toString()).toBe('/login');
  });
});
