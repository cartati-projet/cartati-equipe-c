import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { CopyId } from '../shared/copy-id';
import { ApiService } from '../core/api.service';
import { describeError } from '../core/errors';
import { CARD_STATUS_LABEL, CARD_TYPE_LABEL, LEDGER_LABEL, ROLE_LABEL, formatDateTime } from '../core/labels';
import { Account, Card, CardCreated, Holder, Integrity, LedgerEntry, User } from '../core/models';
import { centsToInput, formatMoney, groupCardNumber, groupMasked, parseMoneyToCents } from '../core/money';

type Panel = { kind: 'limits' | 'topup'; cardId: string };

const moneyValid = (c: { value: string }) => (parseMoneyToCents(c.value) === null ? { money: true } : null);

/** Fiche d'un porteur : comptes, dépôt, contrôle d'intégrité, journal, cartes et actions sur les cartes. */
@Component({
  selector: 'app-holder-detail',
  imports: [ReactiveFormsModule, RouterLink, CopyId],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <p><a routerLink="/porteurs">← Tous les porteurs</a></p>
      @if (holder(); as h) {
        <div class="page-head">
          <div>
            <h1>{{ h.fullName }}</h1>
          </div>
        </div>
      }
      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }
      @if (notice()) {
        <div class="alert ok" role="status">{{ notice() }}</div>
      }

      @if (user(); as u) {
        <section class="panel">
          <h2>Client</h2>
          <dl class="info">
            <dt>Nom</dt><dd>{{ u.firstName }} {{ u.lastName }}</dd>
            <dt>Téléphone (identifiant de connexion)</dt><dd class="mono">{{ u.phoneNumber }}</dd>
            <dt>E-mail</dt><dd>{{ u.email ?? '—' }}</dd>
            <dt>Profil</dt><dd>{{ roleLabel[u.role] }}</dd>
            <dt>Accès aux applications</dt>
            <dd>
              <span class="chip" [class.ACTIVE]="u.status === 'ACTIVE'" [class.BLOCKED]="u.status === 'BLOCKED'">
                {{ u.status === 'ACTIVE' ? 'Actif' : 'Bloqué' }}
              </span>
              @if (u.mustChangePassword) { <span class="chip INACTIVE">Mot de passe provisoire</span> }
            </dd>
            <dt>Client depuis</dt><dd>{{ date(u.createdAt) }}</dd>
          </dl>
        </section>
      }

      <section class="panel">
        <h2>Comptes</h2>
        @if (accounts().length === 0 && !loading()) {
          <p class="muted">Aucun compte.</p>
        }
        @for (a of accounts(); track a.id) {
          <div class="account">
            <div class="row between">
              <div>
                <strong>{{ a.kind === 'MAIN' ? 'Compte principal' : 'Compte prépayé' }}</strong>
              </div>
              <div class="row">
                <button class="btn secondary small" type="button" (click)="checkIntegrity(a.id)">Contrôle d'intégrité</button>
                <button class="btn secondary small" type="button" (click)="toggleLedger(a.id)">
                  {{ ledgerOf() === a.id ? 'Masquer les mouvements' : 'Mouvements' }}
                </button>
              </div>
            </div>
            <div class="grid cols-2">
              <div><div class="muted small">Solde</div><div class="big-amount">{{ money(a.balanceCents, a.currency) }}</div></div>
              <div>
                <div class="muted small">Réservé / disponible</div>
                <div class="amount">{{ money(a.reservedCents, a.currency) }} / {{ money(a.availableCents, a.currency) }}</div>
              </div>
            </div>

            @if (integrity()?.accountId === a.id) {
              @if (integrity()!.consistent) {
                <div class="alert ok" role="status">Intégrité correcte : le solde correspond à la somme du journal.</div>
              } @else {
                <div class="alert error" role="alert">
                  Écart détecté : solde {{ money(integrity()!.balanceCents, a.currency) }} contre journal
                  {{ money(integrity()!.ledgerBalanceCents, a.currency) }}.
                </div>
              }
            }

            @if (a.kind === 'MAIN') {
              <form class="row" [formGroup]="depositForm" (ngSubmit)="deposit(a.id)">
                <input type="text" formControlName="amount" inputmode="decimal" aria-label="Montant du dépôt en MAD" placeholder="Montant en MAD" />
                <button class="btn small" type="submit" [disabled]="depositForm.invalid || busy()">Déposer des espèces</button>
              </form>
            }

            @if (ledgerOf() === a.id) {
              <table class="ledger">
                <thead><tr><th>Date</th><th>Type</th><th class="right">Montant</th><th>Transaction</th></tr></thead>
                <tbody>
                  @for (e of ledger(); track e.id) {
                    <tr>
                      <td>{{ date(e.createdAt) }}</td>
                      <td>{{ ledgerLabel[e.type] }}</td>
                      <td class="right amount">{{ money(e.amountCents, a.currency) }}</td>
                      <td>@if (e.transactionId) { <app-id [value]="e.transactionId" /> } @else { — }</td>
                    </tr>
                  } @empty {
                    <tr><td colspan="4" class="muted">Aucun mouvement.</td></tr>
                  }
                </tbody>
              </table>
            }
          </div>
        }
      </section>

      <section class="panel">
        <div class="row between">
          <h2>Cartes</h2>
        </div>
        @if (created(); as c) {
          <div class="alert ok" role="status">
            <strong>Carte émise.</strong> Notez le numéro et le CVV : ils ne seront plus jamais affichés.
            <div class="mono secret">{{ groupCardNumber(c.number) }} — exp. {{ c.card.expiryMonth }}/{{ c.card.expiryYear }} — CVV {{ c.cvv }}</div>
            <button class="btn secondary small" type="button" (click)="created.set(null)">J'ai noté</button>
          </div>
        }

        <table>
          <thead><tr><th>Carte</th><th>État</th><th>Expiration</th><th></th></tr></thead>
          <tbody>
            @for (c of cards(); track c.id) {
              <tr>
                <td>
                  <strong>{{ typeLabel[c.type] }}</strong><br />
                  <span class="mono">{{ masked(c.maskedNumber) }}</span>
                  @if (c.walletActive) { <span class="chip">Portefeuille</span> }
                </td>
                <td><span class="chip" [class]="c.status">{{ statusLabel[c.status] }}</span></td>
                <td class="mono">{{ c.expiryMonth }}/{{ c.expiryYear }}</td>
                <td class="right">
                  <div class="row actions">
                    @if (c.status === 'INACTIVE') {
                      <button class="btn small" type="button" [disabled]="busy()" (click)="run('Carte activée.', api.activateCard(c.id))">Activer</button>
                    }
                    @if (c.status === 'ACTIVE' || c.status === 'INACTIVE') {
                      <button class="btn danger small" type="button" [disabled]="busy()" (click)="run('Carte bloquée.', api.blockCard(c.id))">Bloquer</button>
                    }
                    @if (c.status === 'BLOCKED') {
                      <button class="btn accent small" type="button" [disabled]="busy()" (click)="run('Carte débloquée.', api.unblockCard(c.id))">Débloquer</button>
                    }
                    <button class="btn secondary small" type="button" (click)="openPanel('limits', c)">Plafonds</button>
                    @if (c.type === 'PREPAID') {
                      <button class="btn secondary small" type="button" (click)="openPanel('topup', c)">Recharger</button>
                    }
                  </div>
                </td>
              </tr>
              @if (panel()?.cardId === c.id) {
                <tr>
                  <td colspan="4">
                    @if (panel()!.kind === 'limits') {
                      <form class="limits" [formGroup]="limitsForm" (ngSubmit)="saveLimits(c.id)">
                        <div class="grid cols-2">
                          <div class="field"><label for="perTx">Par opération (MAD)</label><input id="perTx" type="text" formControlName="perTx" /></div>
                          <div class="field"><label for="daily">Par jour (MAD)</label><input id="daily" type="text" formControlName="daily" /></div>
                          <div class="field"><label for="monthly">Par mois (MAD)</label><input id="monthly" type="text" formControlName="monthly" /></div>
                          <div class="field"><label for="perTxMax">Maximum par opération (MAD)</label><input id="perTxMax" type="text" formControlName="perTxMax" /></div>
                          <div class="field"><label for="dailyMax">Maximum par jour (MAD)</label><input id="dailyMax" type="text" formControlName="dailyMax" /></div>
                          <div class="field"><label for="monthlyMax">Maximum par mois (MAD)</label><input id="monthlyMax" type="text" formControlName="monthlyMax" /></div>
                        </div>
                        <p class="hint">Les maximums sont fixés par la banque : le porteur ne peut pas les dépasser.</p>
                        <div class="row">
                          <button class="btn small" type="submit" [disabled]="limitsForm.invalid || busy()">Enregistrer</button>
                          <button class="btn secondary small" type="button" (click)="panel.set(null)">Annuler</button>
                        </div>
                      </form>
                    } @else {
                      <form class="row" [formGroup]="depositForm" (ngSubmit)="topUp(c.id)">
                        <input type="text" formControlName="amount" inputmode="decimal" aria-label="Montant de la recharge en MAD" placeholder="Montant en MAD" />
                        <button class="btn small" type="submit" [disabled]="depositForm.invalid || busy()">Recharger depuis le compte principal</button>
                        <button class="btn secondary small" type="button" (click)="panel.set(null)">Annuler</button>
                      </form>
                    }
                  </td>
                </tr>
              }
            } @empty {
              <tr><td colspan="4" class="muted">Aucune carte.</td></tr>
            }
          </tbody>
        </table>

        <h3>Émettre une carte</h3>
        <form class="row" [formGroup]="newCardForm" (ngSubmit)="issue()">
          <select formControlName="type" aria-label="Type de carte">
            <option value="CLASSIC">Classique (compte principal)</option>
            <option value="PREPAID">Prépayée</option>
          </select>
          @if (newCardForm.controls.type.value === 'PREPAID') {
            <input type="text" formControlName="topUp" inputmode="decimal" aria-label="Recharge initiale en MAD" placeholder="Recharge initiale en MAD" />
          }
          <button class="btn accent small" type="submit" [disabled]="newCardForm.invalid || busy()">Émettre</button>
        </form>
        <p class="hint">La carte est créée inactive : cliquez sur « Activer » pour qu'elle puisse payer. Les cartes virtuelles sont créées par le porteur lui-même.</p>
      </section>
    </main>
  `,
  styles: `
    .account { border: 1px solid var(--line); border-radius: 12px; padding: 0.9rem 1rem; margin-bottom: 0.9rem; }
    .actions { justify-content: flex-end; }
    .secret { background: #fff8e1; padding: 0.35rem 0.6rem; border-radius: 6px; margin: 0.5rem 0; width: fit-content; font-weight: 700; }
    .ledger { margin-top: 0.8rem; }
    .info { display: grid; grid-template-columns: max-content 1fr; gap: 0.45rem 1.4rem; margin: 0.6rem 0 0; }
    .info dt { color: var(--muted); }
    .info dd { margin: 0; font-weight: 600; }
    form.row input { width: auto; flex: 1 1 200px; }
    select { width: auto; }
  `,
})
export class HolderDetailPage implements OnInit {
  readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);

  /** Identifiant du porteur, lu dans l'URL. */
  readonly id = input.required<string>();

  readonly holder = signal<Holder | null>(null);
  readonly user = signal<User | null>(null);
  readonly accounts = signal<Account[]>([]);
  readonly cards = signal<Card[]>([]);
  readonly ledger = signal<LedgerEntry[]>([]);
  readonly ledgerOf = signal<string | null>(null);
  readonly integrity = signal<Integrity | null>(null);
  readonly created = signal<CardCreated | null>(null);
  readonly panel = signal<Panel | null>(null);

  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly notice = signal<string | null>(null);

  readonly mainAccount = computed(() => this.accounts().find((a) => a.kind === 'MAIN') ?? null);

  readonly typeLabel = CARD_TYPE_LABEL;
  readonly statusLabel = CARD_STATUS_LABEL;
  readonly ledgerLabel = LEDGER_LABEL;
  readonly roleLabel = ROLE_LABEL;
  readonly groupCardNumber = groupCardNumber;
  readonly masked = groupMasked;
  readonly money = formatMoney;
  readonly date = formatDateTime;

  readonly depositForm = this.fb.nonNullable.group({ amount: ['', [Validators.required, moneyValid]] });
  readonly newCardForm = this.fb.nonNullable.group({
    type: ['CLASSIC' as 'CLASSIC' | 'PREPAID'],
    topUp: ['0', [moneyValid]],
  });
  readonly limitsForm = this.fb.nonNullable.group({
    perTx: ['', [Validators.required, moneyValid]],
    daily: ['', [Validators.required, moneyValid]],
    monthly: ['', [Validators.required, moneyValid]],
    perTxMax: ['', [moneyValid]],
    dailyMax: ['', [moneyValid]],
    monthlyMax: ['', [moneyValid]],
  });

  ngOnInit(): void {
    this.reload();
  }

  /** Recharge porteur, comptes et cartes. */
  reload(): void {
    this.loading.set(true);
    const id = this.id();
    this.api.holder(id).subscribe({
      next: (h) => {
        this.holder.set(h);
        // Coordonnées du client : si elles ne peuvent pas être lues, la fiche reste utilisable sans cette section.
        this.api.user(h.userId).subscribe({
          next: (u) => this.user.set(u),
          error: () => this.user.set(null),
        });
      },
      error: (err: unknown) => this.error.set(describeError(err)),
    });
    this.api.accounts(id).subscribe({
      next: (list) => this.accounts.set(list),
      error: (err: unknown) => this.error.set(describeError(err)),
    });
    this.api.cards(id).subscribe({
      next: (list) => {
        this.cards.set(list);
        this.loading.set(false);
      },
      error: (err: unknown) => {
        this.error.set(describeError(err));
        this.loading.set(false);
      },
    });
  }

  /** Lance une action, affiche son résultat, puis recharge la fiche. */
  run(message: string, request: Observable<unknown>, after?: () => void): void {
    this.busy.set(true);
    this.error.set(null);
    this.notice.set(null);
    request.subscribe({
      next: () => {
        this.busy.set(false);
        this.notice.set(message);
        after?.();
        this.reload();
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  deposit(accountId: string): void {
    const cents = parseMoneyToCents(this.depositForm.controls.amount.value);
    if (cents === null || cents < 1) {
      this.error.set('Saisissez un montant supérieur à zéro.');
      return;
    }
    this.run('Dépôt enregistré.', this.api.deposit(accountId, cents), () => this.depositForm.reset({ amount: '' }));
  }

  topUp(cardId: string): void {
    const cents = parseMoneyToCents(this.depositForm.controls.amount.value);
    if (cents === null || cents < 1) {
      this.error.set('Saisissez un montant supérieur à zéro.');
      return;
    }
    this.run('Carte rechargée.', this.api.topUp(cardId, cents), () => {
      this.depositForm.reset({ amount: '' });
      this.panel.set(null);
    });
  }

  issue(): void {
    const v = this.newCardForm.getRawValue();
    this.error.set(null);
    if (v.type === 'CLASSIC') {
      const main = this.mainAccount();
      if (!main) {
        this.error.set("Ce porteur n'a pas de compte principal.");
        return;
      }
      this.createCard({ type: 'CLASSIC', accountId: main.id });
      return;
    }
    const cents = parseMoneyToCents(v.topUp);
    if (cents === null) {
      this.error.set('Recharge initiale invalide.');
      return;
    }
    this.createCard({ type: 'PREPAID', holderId: this.id(), initialTopUpCents: cents });
  }

  private createCard(request: Parameters<ApiService['createCard']>[0]): void {
    this.busy.set(true);
    this.notice.set(null);
    this.api.createCard(request).subscribe({
      next: (result) => {
        this.busy.set(false);
        this.created.set(result);
        this.reload();
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  openPanel(kind: Panel['kind'], card: Card): void {
    this.error.set(null);
    if (this.panel()?.cardId === card.id && this.panel()?.kind === kind) {
      this.panel.set(null);
      return;
    }
    if (kind === 'limits' && card.limits) {
      const l = card.limits;
      this.limitsForm.setValue({
        perTx: centsToInput(l.perTxCents),
        daily: centsToInput(l.dailyCents),
        monthly: centsToInput(l.monthlyCents),
        perTxMax: centsToInput(l.perTxCeilingCents),
        dailyMax: centsToInput(l.dailyCeilingCents),
        monthlyMax: centsToInput(l.monthlyCeilingCents),
      });
    }
    this.depositForm.reset({ amount: '' });
    this.panel.set({ kind, cardId: card.id });
  }

  saveLimits(cardId: string): void {
    const v = this.limitsForm.getRawValue();
    const perTx = parseMoneyToCents(v.perTx);
    const daily = parseMoneyToCents(v.daily);
    const monthly = parseMoneyToCents(v.monthly);
    if (perTx === null || daily === null || monthly === null || perTx < 1) {
      this.error.set('Les trois plafonds sont obligatoires et supérieurs à zéro.');
      return;
    }
    if (!(perTx <= daily && daily <= monthly)) {
      this.error.set('Il faut : par opération ≤ par jour ≤ par mois.');
      return;
    }
    const request = {
      perTxCents: perTx,
      dailyCents: daily,
      monthlyCents: monthly,
      perTxCeilingCents: parseMoneyToCents(v.perTxMax) ?? undefined,
      dailyCeilingCents: parseMoneyToCents(v.dailyMax) ?? undefined,
      monthlyCeilingCents: parseMoneyToCents(v.monthlyMax) ?? undefined,
    };
    this.run('Plafonds mis à jour.', this.api.updateLimits(cardId, request), () => this.panel.set(null));
  }

  checkIntegrity(accountId: string): void {
    this.error.set(null);
    this.api.integrity(accountId).subscribe({
      next: (r) => this.integrity.set(r),
      error: (err: unknown) => this.error.set(describeError(err)),
    });
  }

  toggleLedger(accountId: string): void {
    if (this.ledgerOf() === accountId) {
      this.ledgerOf.set(null);
      return;
    }
    this.api.ledger(accountId).subscribe({
      next: (page) => {
        this.ledger.set(page.items);
        this.ledgerOf.set(accountId);
      },
      error: (err: unknown) => this.error.set(describeError(err)),
    });
  }
}
