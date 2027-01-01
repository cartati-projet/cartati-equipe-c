import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { tap } from 'rxjs';
import { decodeJwt, isExpired } from './jwt';
import { LoginResponse, Role } from './models';

const STORAGE_KEY = 'cartati.backoffice.session';

interface Session {
  token: string;
  userId: string;
  role: Role;
  passwordChangeRequired: boolean;
}

/**
 * Session de l'agent ou de l'administrateur. Le jeton JWT est gardé dans sessionStorage : il disparaît à la
 * fermeture de l'onglet. Le serveur revérifie toujours la signature et le rôle ; ce qui est stocké ici ne sert
 * qu'à décider quoi afficher.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly session = signal<Session | null>(this.restore());

  readonly token = computed(() => this.session()?.token ?? null);
  readonly role = computed(() => this.session()?.role ?? null);
  readonly isAdmin = computed(() => this.session()?.role === 'ADMIN');
  readonly passwordChangeRequired = computed(() => this.session()?.passwordChangeRequired ?? false);

  isAuthenticated(): boolean {
    const current = this.session();
    if (!current) {
      return false;
    }
    if (isExpired(current.token)) {
      this.clear();
      return false;
    }
    return true;
  }

  login(phoneNumber: string, password: string) {
    return this.http
      .post<LoginResponse>('/api/auth/login', { phoneNumber: phoneNumber.trim(), password })
      .pipe(
        tap((response) => {
          this.save({
            token: response.token,
            userId: response.userId,
            role: response.role,
            passwordChangeRequired: response.passwordChangeRequired,
          });
        }),
      );
  }

  changePassword(currentPassword: string, newPassword: string) {
    return this.http.post<void>('/api/auth/change-password', { currentPassword, newPassword });
  }

  /** Déconnecte et renvoie vers la page de connexion. */
  logout(reason?: 'expired' | 'password-changed' | 'role'): void {
    this.clear();
    void this.router.navigate(['/login'], reason ? { queryParams: { reason } } : {});
  }

  private save(session: Session): void {
    this.session.set(session);
    try {
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session));
    } catch {
      // Stockage indisponible : la session reste seulement en mémoire.
    }
  }

  private clear(): void {
    this.session.set(null);
    try {
      sessionStorage.removeItem(STORAGE_KEY);
    } catch {
      // rien à faire
    }
  }

  private restore(): Session | null {
    try {
      const raw = sessionStorage.getItem(STORAGE_KEY);
      if (!raw) {
        return null;
      }
      const parsed = JSON.parse(raw) as Session;
      if (typeof parsed.token !== 'string' || isExpired(parsed.token) || !decodeJwt(parsed.token)) {
        return null;
      }
      return parsed;
    } catch {
      return null;
    }
  }
}
