import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { AuthService } from '../core/auth.service';
import { describeError } from '../core/errors';

/** Même règle que le serveur : 10 à 64 caractères avec une minuscule, une majuscule et un chiffre. */
export function passwordStrength(control: AbstractControl): ValidationErrors | null {
  const value = String(control.value ?? '');
  return /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).+$/.test(value) ? null : { weak: true };
}

export function sameAs(otherName: string) {
  return (control: AbstractControl): ValidationErrors | null => {
    const other = control.parent?.get(otherName)?.value;
    return control.value === other ? null : { mismatch: true };
  };
}

@Component({
  selector: 'app-change-password',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="auth">
      <form class="panel" [formGroup]="form" (ngSubmit)="submit()">
        <h1>Changer mon mot de passe</h1>
        <p class="muted">
          Pour votre sécurité, le mot de passe provisoire remis par l’administrateur doit être remplacé avant tout.
        </p>
        @if (error()) {
          <div class="alert error" role="alert">{{ error() }}</div>
        }
        <div class="field">
          <label for="current">Mot de passe actuel</label>
          <input id="current" type="password" formControlName="currentPassword" autocomplete="current-password" />
        </div>
        <div class="field">
          <label for="new">Nouveau mot de passe</label>
          <input id="new" type="password" formControlName="newPassword" autocomplete="new-password" />
          <div class="hint">10 à 64 caractères, avec une minuscule, une majuscule et un chiffre.</div>
          @if (form.controls.newPassword.touched && form.controls.newPassword.invalid) {
            <div class="field-error">Mot de passe trop faible ou de longueur incorrecte.</div>
          }
        </div>
        <div class="field">
          <label for="confirm">Confirmer le nouveau mot de passe</label>
          <input id="confirm" type="password" formControlName="confirm" autocomplete="new-password" />
          @if (form.controls.confirm.touched && form.controls.confirm.hasError('mismatch')) {
            <div class="field-error">Les deux mots de passe ne sont pas identiques.</div>
          }
        </div>
        <button class="btn" type="submit" [disabled]="form.invalid || busy()">
          {{ busy() ? 'Enregistrement…' : 'Changer mon mot de passe' }}
        </button>
      </form>
    </main>
  `,
  styles: `
    .auth { min-height: 100vh; display: grid; place-items: center; padding: 1rem;
      background: linear-gradient(160deg, #0b2545 0%, #13315c 55%, #0f9d8f 140%); }
    form { width: 100%; max-width: 420px; }
    .btn { width: 100%; }
  `,
})
export class ChangePasswordPage {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);

  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    currentPassword: ['', [Validators.required]],
    newPassword: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(64), passwordStrength]],
    confirm: ['', [Validators.required, sameAs('newPassword')]],
  });

  constructor() {
    // La confirmation doit être revalidée quand le nouveau mot de passe change.
    this.form.controls.newPassword.valueChanges.subscribe(() => this.form.controls.confirm.updateValueAndValidity());
  }

  submit(): void {
    if (this.form.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    const { currentPassword, newPassword } = this.form.getRawValue();
    this.auth.changePassword(currentPassword, newPassword).subscribe({
      next: () => {
        this.busy.set(false);
        // Le jeton actuel porte encore « mot de passe provisoire » : on repart d'une connexion propre.
        this.auth.logout('password-changed');
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }
}
