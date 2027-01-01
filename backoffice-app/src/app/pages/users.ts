import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiService } from '../core/api.service';
import { describeError } from '../core/errors';
import { ROLE_LABEL, formatDateTime } from '../core/labels';
import { CreatedUser, Role, User } from '../core/models';

/** Administration des utilisateurs (réservée à l'administrateur) : liste, création de tout rôle, blocage. */
@Component({
  selector: 'app-users',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <div class="page-head">
        <div>
          <h1>Utilisateurs</h1>
          <p class="muted">Tous les comptes de la plateforme. Un client créé ici devient porteur depuis « Nouveau client ».</p>
        </div>
      </div>

      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }
      @if (notice()) {
        <div class="alert ok" role="status">{{ notice() }}</div>
      }
      @if (created(); as c) {
        <div class="alert ok" role="status">
          <strong>Utilisateur créé : {{ c.user.firstName }} {{ c.user.lastName }}.</strong>
          Mot de passe provisoire (affiché une seule fois) :
          <span class="mono secret">{{ c.temporaryPassword }}</span>
          <button class="btn secondary small" type="button" (click)="created.set(null)">J'ai noté</button>
        </div>
      }

      <section class="panel">
        <h2>Créer un utilisateur</h2>
        <form [formGroup]="form" (ngSubmit)="create()">
          <div class="grid cols-2">
            <div class="field"><label for="u-first">Prénom</label><input id="u-first" type="text" formControlName="firstName" /></div>
            <div class="field"><label for="u-last">Nom</label><input id="u-last" type="text" formControlName="lastName" /></div>
            <div class="field">
              <label for="u-phone">Téléphone mobile</label>
              <input id="u-phone" type="tel" formControlName="phoneNumber" />
              @if (form.controls.phoneNumber.touched && form.controls.phoneNumber.invalid) {
                <div class="field-error">Numéro invalide (10 chiffres, commençant par 05, 06 ou 07).</div>
              }
            </div>
            <div class="field"><label for="u-email">E-mail</label><input id="u-email" type="text" formControlName="email" /></div>
            <div class="field"><label for="u-cin">CIN</label><input id="u-cin" type="text" formControlName="nationalId" /></div>
            <div class="field">
              <label for="u-role">Rôle</label>
              <select id="u-role" formControlName="role">
                @for (r of roles; track r) {
                  <option [value]="r">{{ roleLabel[r] }}</option>
                }
              </select>
            </div>
          </div>
          <button class="btn" type="submit" [disabled]="form.invalid || busy()">Créer</button>
        </form>
      </section>

      <section class="panel">
        <h2>Liste</h2>
        @if (loading()) {
          <p class="muted">Chargement…</p>
        } @else {
          <table>
            <thead><tr><th>Nom</th><th>Téléphone</th><th>Rôle</th><th>État</th><th>Créé le</th><th></th></tr></thead>
            <tbody>
              @for (u of users(); track u.id) {
                <tr>
                  <td>{{ u.firstName }} {{ u.lastName }}</td>
                  <td class="mono">{{ u.phoneNumber }}</td>
                  <td>{{ roleLabel[u.role] }}</td>
                  <td>
                    <span class="chip" [class.ACTIVE]="u.status === 'ACTIVE'" [class.BLOCKED]="u.status === 'BLOCKED'">
                      {{ u.status === 'ACTIVE' ? 'Actif' : 'Bloqué' }}
                    </span>
                    @if (u.mustChangePassword) { <span class="chip INACTIVE">Mot de passe provisoire</span> }
                  </td>
                  <td>{{ date(u.createdAt) }}</td>
                  <td class="right">
                    @if (u.status === 'ACTIVE') {
                      <button class="btn danger small" type="button" [disabled]="busy()" (click)="block(u)">Bloquer</button>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
          <div class="row between pager">
            <span class="muted small">Page {{ page() + 1 }} sur {{ totalPages() || 1 }} — {{ total() }} utilisateur(s)</span>
            <div class="row">
              <button class="btn secondary small" type="button" [disabled]="page() === 0" (click)="load(page() - 1)">Précédente</button>
              <button class="btn secondary small" type="button" [disabled]="page() + 1 >= totalPages()" (click)="load(page() + 1)">Suivante</button>
            </div>
          </div>
        }
      </section>
    </main>
  `,
  styles: `
    .secret { background: #fff8e1; padding: 0.1rem 0.5rem; border-radius: 6px; margin: 0 0.5rem; font-weight: 700; }
    .pager { margin-top: 0.8rem; }
  `,
})
export class UsersPage implements OnInit {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);

  readonly roles: Role[] = ['CLIENT', 'MERCHANT', 'AGENT', 'ADMIN'];
  readonly roleLabel = ROLE_LABEL;
  readonly date = formatDateTime;

  readonly users = signal<User[]>([]);
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly total = signal(0);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly notice = signal<string | null>(null);
  readonly created = signal<CreatedUser | null>(null);

  readonly form = this.fb.nonNullable.group({
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    phoneNumber: ['', [Validators.required, Validators.pattern(/^0[5-7][0-9]{8}$/)]],
    email: ['', [Validators.email, Validators.maxLength(150)]],
    nationalId: ['', [Validators.required, Validators.maxLength(20)]],
    role: ['CLIENT' as Role],
  });

  ngOnInit(): void {
    this.load(0);
  }

  load(page: number): void {
    this.loading.set(true);
    this.api.users(page).subscribe({
      next: (result) => {
        this.users.set(result.content);
        this.page.set(result.number);
        this.totalPages.set(result.totalPages);
        this.total.set(result.totalElements);
        this.loading.set(false);
      },
      error: (err: unknown) => {
        this.error.set(describeError(err));
        this.loading.set(false);
      },
    });
  }

  create(): void {
    if (this.form.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.notice.set(null);
    this.api.createUser(this.form.getRawValue()).subscribe({
      next: (result) => {
        this.busy.set(false);
        this.created.set(result);
        this.form.reset({ firstName: '', lastName: '', phoneNumber: '', email: '', nationalId: '', role: 'CLIENT' });
        this.load(0);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  block(user: User): void {
    this.busy.set(true);
    this.error.set(null);
    this.api.blockUser(user.id).subscribe({
      next: () => {
        this.busy.set(false);
        this.notice.set(`${user.firstName} ${user.lastName} est bloqué.`);
        this.load(this.page());
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }
}
