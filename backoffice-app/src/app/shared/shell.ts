import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { ROLE_LABEL } from '../core/labels';

/** Cadre commun des pages du personnel : en-tête, rôle de la personne connectée et navigation. */
@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="top">
      <a class="brand" routerLink="/">CARTATI <span>Back-office</span></a>
      <div class="row">
        @if (auth.role(); as role) {
          <span class="role">{{ roleLabel[role] }}</span>
        }
        <button class="btn secondary small" type="button" (click)="auth.logout()">Déconnexion</button>
      </div>
    </header>
    <nav class="tabs" aria-label="Navigation principale">
      <a routerLink="/porteurs" routerLinkActive="on">Porteurs et cartes</a>
      <a routerLink="/nouveau-client" routerLinkActive="on">Nouveau client</a>
      @if (auth.isAdmin()) {
        <a routerLink="/utilisateurs" routerLinkActive="on">Utilisateurs</a>
      }
      <a routerLink="/switch" routerLinkActive="on">Switch</a>
      <a routerLink="/compensation" routerLinkActive="on">Compensation</a>
      <a routerLink="/reconciliation" routerLinkActive="on">Réconciliation</a>
    </nav>
    <router-outlet />
  `,
  styles: `
    .top { background: var(--navy); color: #fff; display: flex; justify-content: space-between; align-items: center;
      padding: 0.6rem 1rem; position: sticky; top: 0; z-index: 5; }
    .brand { color: #fff; text-decoration: none; font-weight: 800; letter-spacing: 0.06em; }
    .brand span { font-weight: 500; letter-spacing: 0; opacity: 0.8; margin-left: 0.4rem; }
    .role { font-size: 0.8rem; font-weight: 700; background: rgba(255, 255, 255, 0.16); padding: 0.15rem 0.7rem; border-radius: 999px; }
    .tabs { display: flex; gap: 0.25rem; padding: 0.4rem 1rem; background: #fff; border-bottom: 1px solid var(--line);
      position: sticky; top: 56px; z-index: 4; overflow-x: auto; }
    .tabs a { padding: 0.5rem 0.9rem; border-radius: 999px; text-decoration: none; color: var(--muted); font-weight: 600; white-space: nowrap; }
    .tabs a.on { background: #e6eef8; color: var(--navy); }
  `,
})
export class Shell {
  readonly auth = inject(AuthService);
  readonly roleLabel = ROLE_LABEL;
}
