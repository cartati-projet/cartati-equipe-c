import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { ApiService } from '../core/api.service';
import { describeError } from '../core/errors';
import { CardCreated, CreatedUser, Holder } from '../core/models';
import { formatMoney, groupCardNumber, parseMoneyToCents } from '../core/money';

type Step = 'user' | 'holder' | 'account' | 'card' | 'activate';

const STEP_LABEL: Record<Step, string> = {
  user: 'Création de l’utilisateur',
  holder: 'Création du porteur',
  account: 'Ouverture du compte',
  card: 'Émission de la carte',
  activate: 'Activation de la carte',
};

/**
 * Ouverture d'un client en une seule fois : utilisateur, porteur, compte (avec dépôt initial) puis carte classique
 * activée. Chaque étape garde son résultat : si l'une échoue, « Reprendre » repart de cette étape sans rien recréer.
 */
@Component({
  selector: 'app-new-client',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <div class="page-head">
        <div>
          <h1>Nouveau client</h1>
          <p class="muted">Crée le compte d'accès, le porteur, le compte bancaire et la carte en une seule opération.</p>
        </div>
      </div>

      @if (!done()) {
        <form class="panel" [formGroup]="form" (ngSubmit)="submit()">
          <div class="grid cols-2">
            <div class="field">
              <label for="firstName">Prénom</label>
              <input id="firstName" type="text" formControlName="firstName" />
            </div>
            <div class="field">
              <label for="lastName">Nom</label>
              <input id="lastName" type="text" formControlName="lastName" />
            </div>
            <div class="field">
              <label for="phone">Téléphone mobile</label>
              <input id="phone" type="tel" formControlName="phoneNumber" inputmode="tel" />
              <div class="hint">10 chiffres, par exemple 0611111111.</div>
              @if (form.controls.phoneNumber.touched && form.controls.phoneNumber.invalid) {
                <div class="field-error">Numéro invalide (06, 07 ou 05, puis 8 chiffres).</div>
              }
            </div>
            <div class="field">
              <label for="email">E-mail</label>
              <input id="email" type="text" formControlName="email" />
            </div>
            <div class="field">
              <label for="nationalId">CIN</label>
              <input id="nationalId" type="text" formControlName="nationalId" />
            </div>
            <div class="field">
              <label for="deposit">Dépôt initial (MAD)</label>
              <input id="deposit" type="text" formControlName="deposit" inputmode="decimal" />
              <div class="hint">Par exemple 10000 ou 250,50. Peut être 0.</div>
              @if (form.controls.deposit.touched && form.controls.deposit.invalid) {
                <div class="field-error">Montant invalide.</div>
              }
            </div>
          </div>
          <div class="field">
            <label><input type="checkbox" formControlName="withCard" /> Émettre et activer une carte classique</label>
          </div>

          @if (error()) {
            <div class="alert error" role="alert">
              <strong>{{ stepLabel[failedStep()!] }} : échec.</strong> {{ error() }}
            </div>
          }
          @if (progress().length > 0) {
            <ul class="steps" aria-label="Avancement">
              @for (s of progress(); track s) {
                <li>✓ {{ stepLabel[s] }}</li>
              }
            </ul>
          }

          <button class="btn accent" type="submit" [disabled]="form.invalid || busy()">
            {{ busy() ? 'En cours…' : failedStep() ? 'Reprendre' : 'Créer le client' }}
          </button>
        </form>
      } @else {
        <section class="panel">
          <div class="alert ok" role="status">
            <strong>Client créé.</strong> Notez ces informations maintenant : le mot de passe provisoire et les
            données de la carte ne seront plus jamais affichés.
          </div>
          <dl class="summary">
            <dt>Client</dt><dd>{{ holder()?.fullName }}</dd>
            <dt>Téléphone (identifiant)</dt><dd class="mono">{{ created()?.user?.phoneNumber }}</dd>
            <dt>Mot de passe provisoire</dt><dd class="mono secret">{{ created()?.temporaryPassword }}</dd>
            <dt>Dépôt initial</dt><dd>{{ depositLabel() }}</dd>
            @if (card(); as c) {
              <dt>Numéro de carte</dt><dd class="mono secret">{{ groupCardNumber(c.number) }}</dd>
              <dt>Expiration</dt><dd class="mono">{{ c.card.expiryMonth }}/{{ c.card.expiryYear }}</dd>
              <dt>CVV</dt><dd class="mono secret">{{ c.cvv }}</dd>
            }
          </dl>
          <p class="muted small">Le client devra changer son mot de passe à sa première connexion sur l'application porteur.</p>
          <div class="row">
            @if (holder(); as h) {
              <a class="btn" [routerLink]="['/porteurs', h.id]">Voir la fiche du porteur</a>
            }
            <button class="btn secondary" type="button" (click)="reset()">Créer un autre client</button>
          </div>
        </section>
      }
    </main>
  `,
  styles: `
    .steps { list-style: none; padding: 0; margin: 0 0 1rem; color: var(--ok); font-weight: 600; }
    .summary { display: grid; grid-template-columns: max-content 1fr; gap: 0.4rem 1.2rem; margin: 1rem 0; }
    .summary dt { color: var(--muted); }
    .summary dd { margin: 0; font-weight: 600; }
    .secret { background: #fff8e1; padding: 0.1rem 0.5rem; border-radius: 6px; width: fit-content; }
  `,
})
export class NewClientPage {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);

  readonly stepLabel = STEP_LABEL;
  readonly groupCardNumber = groupCardNumber;

  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly failedStep = signal<Step | null>(null);
  readonly progress = signal<Step[]>([]);
  readonly done = signal(false);

  readonly created = signal<CreatedUser | null>(null);
  readonly holder = signal<Holder | null>(null);
  readonly accountId = signal<string | null>(null);
  readonly card = signal<CardCreated | null>(null);
  readonly activated = signal(false);
  readonly depositLabel = signal('');

  readonly form = this.fb.nonNullable.group({
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    phoneNumber: ['', [Validators.required, Validators.pattern(/^0[5-7][0-9]{8}$/)]],
    email: ['', [Validators.email, Validators.maxLength(150)]],
    nationalId: ['', [Validators.required, Validators.maxLength(20)]],
    deposit: ['0', [Validators.required, (c: { value: string }) => (parseMoneyToCents(c.value) === null ? { money: true } : null)]],
    withCard: [true],
  });

  submit(): void {
    if (this.form.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.failedStep.set(null);
    void this.run();
  }

  /** Enchaîne les étapes restantes ; chaque résultat est conservé pour pouvoir reprendre après un échec. */
  private async run(): Promise<void> {
    const v = this.form.getRawValue();
    const depositCents = parseMoneyToCents(v.deposit) ?? 0;
    let step: Step = 'user';
    try {
      if (!this.created()) {
        step = 'user';
        this.created.set(await this.call(this.api.createUser({ ...v, role: 'CLIENT' })));
        this.mark('user');
      }
      if (!this.holder()) {
        step = 'holder';
        const userId = this.created()!.user.id;
        this.holder.set(await this.call(this.api.createHolder(userId, `${v.firstName} ${v.lastName}`.trim())));
        this.mark('holder');
      }
      if (!this.accountId()) {
        step = 'account';
        const account = await this.call(this.api.createAccount(this.holder()!.id, 'MAD', depositCents));
        this.accountId.set(account.id);
        this.depositLabel.set(formatMoney(depositCents));
        this.mark('account');
      }
      if (v.withCard) {
        if (!this.card()) {
          step = 'card';
          this.card.set(await this.call(this.api.createCard({ type: 'CLASSIC', accountId: this.accountId()! })));
          this.mark('card');
        }
        if (!this.activated()) {
          step = 'activate';
          await this.call(this.api.activateCard(this.card()!.card.id));
          this.activated.set(true);
          this.mark('activate');
        }
      }
      this.done.set(true);
    } catch (err) {
      this.failedStep.set(step);
      this.error.set(describeError(err));
    } finally {
      this.busy.set(false);
    }
  }

  private mark(step: Step): void {
    this.progress.update((p) => (p.includes(step) ? p : [...p, step]));
  }

  private call<T>(request: Observable<T>): Promise<T> {
    return new Promise<T>((resolve, reject) => request.subscribe({ next: resolve, error: reject }));
  }

  reset(): void {
    this.created.set(null);
    this.holder.set(null);
    this.accountId.set(null);
    this.card.set(null);
    this.activated.set(false);
    this.progress.set([]);
    this.failedStep.set(null);
    this.error.set(null);
    this.done.set(false);
    this.form.reset({ firstName: '', lastName: '', phoneNumber: '', email: '', nationalId: '', deposit: '0', withCard: true });
  }
}
