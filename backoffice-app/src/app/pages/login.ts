import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { describeError } from '../core/errors';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="auth">
      <form class="panel" [formGroup]="form" (ngSubmit)="submit()" autocomplete="on">
        <h1>Back-office</h1>
        <p class="muted">Réservé aux agents et aux administrateurs de la banque.</p>

        @if (notice()) {
          <div class="alert warn" role="status">{{ notice() }}</div>
        }
        @if (error()) {
          <div class="alert error" role="alert">{{ error() }}</div>
        }

        <div class="field">
          <label for="phone">Numéro de téléphone</label>
          <input id="phone" type="tel" formControlName="phoneNumber" autocomplete="username" inputmode="tel" />
        </div>
        <div class="field">
          <label for="password">Mot de passe</label>
          <input id="password" type="password" formControlName="password" autocomplete="current-password" />
        </div>
        <button class="btn" type="submit" [disabled]="form.invalid || busy()">
          {{ busy() ? 'Connexion…' : 'Se connecter' }}
        </button>
      </form>
    </main>
  `,
  styles: `
    .auth { min-height: 100vh; display: grid; place-items: center; padding: 1rem;
      background: linear-gradient(160deg, #0b2545 0%, #13315c 55%, #0f9d8f 140%); }
    form { width: 100%; max-width: 400px; }
    .btn { width: 100%; }
  `,
})
export class LoginPage {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly notice = signal<string | null>(this.noticeFor(this.route.snapshot.queryParamMap.get('reason')));

  readonly form = this.fb.nonNullable.group({
    phoneNumber: ['', [Validators.required]],
    password: ['', [Validators.required]],
  });

  submit(): void {
    if (this.form.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    const { phoneNumber, password } = this.form.getRawValue();
    this.auth.login(phoneNumber, password).subscribe({
      next: (response) => {
        this.busy.set(false);
        this.form.controls.password.reset('');
        if (response.role !== 'ADMIN' && response.role !== 'AGENT') {
          this.auth.logout('role');
          return;
        }
        void this.router.navigate([response.passwordChangeRequired ? '/change-password' : '/']);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  private noticeFor(reason: string | null): string | null {
    switch (reason) {
      case 'expired':
        return 'Votre session a expiré. Reconnectez-vous.';
      case 'password-changed':
        return 'Mot de passe modifié. Connectez-vous avec le nouveau.';
      case 'role':
        return 'Cette application est réservée au personnel de la banque (agents et administrateurs).';
      default:
        return null;
    }
  }
}
