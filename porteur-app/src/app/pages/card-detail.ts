import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, viewChild, ElementRef } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import qrcode from 'qrcode-generator';
import { forkJoin } from 'rxjs';
import { ApiService } from '../core/api.service';
import { describeError } from '../core/errors';
import { CARD_TYPE_LABEL, LEDGER_LABEL, ledgerEffectCents } from '../core/labels';
import { centsToInput, formatMoney, parseMoneyToCents } from '../core/money';
import { Account, Card, LedgerEntry } from '../core/models';
import { CardVisual } from '../shared/card-visual';

@Component({
  selector: 'app-card-detail',
  imports: [ReactiveFormsModule, RouterLink, CardVisual],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <p><a routerLink="/">← Retour</a></p>
      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }
      @if (info()) {
        <div class="alert ok" role="status">{{ info() }}</div>
      }

      @if (card(); as c) {
        <div class="grid cols-2">
          <div>
            <app-card-visual [card]="c" />
            <div class="row gap-top">
              @if (c.status === 'INACTIVE') {
                <button class="btn accent" type="button" (click)="activate()" [disabled]="busy()">Activer ma carte</button>
              }
              @if (c.status === 'ACTIVE' || c.status === 'INACTIVE') {
                <button class="btn danger" type="button" (click)="askBlock()" [disabled]="busy()">Faire opposition</button>
              }
            </div>
            @if (c.status === 'BLOCKED') {
              <div class="alert warn gap-top">
                Carte bloquée. Seule votre agence peut la débloquer : rapprochez-vous d'elle.
              </div>
            }
          </div>

          <section class="panel">
            <h2>{{ typeLabel() }}</h2>
            @if (account(); as a) {
              <div class="big-amount">{{ money(a.availableCents) }}</div>
              <div class="muted small">disponible sur le compte lié à cette carte</div>
            }
            @if (c.type === 'VIRTUAL') {
              <ul class="plain small">
                <li>Montant maximal par paiement : <strong>{{ c.maxAmountCents !== null ? money(c.maxAmountCents) : '—' }}</strong></li>
                <li>{{ c.singleUse ? 'Usage unique : la carte se ferme après un paiement.' : 'Utilisable plusieurs fois jusqu’à sa date de fin.' }}</li>
              </ul>
            }
          </section>
        </div>

        @if (c.type === 'PREPAID' && c.status !== 'CLOSED' && c.status !== 'EXPIRED') {
          <section class="panel">
            <h2>Recharger la carte</h2>
            <p class="muted small">Le montant est prélevé sur votre compte principal.</p>
            <form class="row" [formGroup]="topUpForm" (ngSubmit)="topUp()">
              <input type="text" inputmode="decimal" formControlName="amount" placeholder="Ex. 150,00" aria-label="Montant à recharger" style="max-width: 200px" />
              <button class="btn" type="submit" [disabled]="busy() || topUpForm.invalid">Recharger</button>
            </form>
          </section>
        }

        @if (c.limits; as l) {
          <section class="panel">
            <h2>Plafonds de paiement</h2>
            <p class="muted small">
              Vous pouvez les baisser ou les relever, dans la limite fixée par la banque. Il faut : par opération ≤ par jour ≤ par mois.
            </p>
            <form [formGroup]="limitsForm" (ngSubmit)="saveLimits()">
              <div class="grid cols-2">
                <div class="field">
                  <label for="perTx">Par opération</label>
                  <input id="perTx" type="text" inputmode="decimal" formControlName="perTx" />
                  <div class="hint">Maximum banque : {{ money(l.perTxCeilingCents) }}</div>
                </div>
                <div class="field">
                  <label for="daily">Par jour</label>
                  <input id="daily" type="text" inputmode="decimal" formControlName="daily" />
                  <div class="hint">Maximum banque : {{ money(l.dailyCeilingCents) }}</div>
                </div>
                <div class="field">
                  <label for="monthly">Par mois</label>
                  <input id="monthly" type="text" inputmode="decimal" formControlName="monthly" />
                  <div class="hint">Maximum banque : {{ money(l.monthlyCeilingCents) }}</div>
                </div>
              </div>
              @if (limitsProblem()) {
                <div class="field-error">{{ limitsProblem() }}</div>
              }
              <button class="btn" type="submit" [disabled]="busy() || !!limitsProblem() || limitsForm.pristine">Enregistrer les plafonds</button>
            </form>
          </section>
        }

        @if (c.status === 'ACTIVE') {
          <section class="panel">
            <h2>Portefeuille mobile</h2>
            @if (walletToken(); as token) {
              <div class="alert ok" role="status">
                <strong>Carte ajoutée au portefeuille.</strong> Présentez ce QR code au commerçant : il ne contient pas
                votre numéro de carte, seulement un jeton. Il n'est affiché qu'<strong>une seule fois</strong>.
              </div>
              <img class="qr" [src]="qrImage()" width="220" height="220" alt="QR code de paiement du portefeuille" />
              <p class="muted small">Pour tester sans caméra, copiez le jeton et collez-le dans le terminal du commerçant.</p>
              <div class="row">
                <button class="btn secondary" type="button" (click)="copyToken(token)">{{ copied() ? 'Copié' : 'Copier le jeton' }}</button>
                <button class="btn" type="button" (click)="hideToken()">J'ai terminé, masquer</button>
              </div>
            }
            @if (c.walletActive) {
              @if (!walletToken()) {
                <p>Cette carte est ajoutée à votre portefeuille mobile. Pour obtenir un nouveau QR code, retirez-la puis ajoutez-la de nouveau.</p>
              }
              <button class="btn secondary" type="button" (click)="wallet(false)" [disabled]="busy()">Retirer du portefeuille</button>
            } @else {
              <p class="muted">Ajoutez la carte pour payer avec votre téléphone.</p>
              <button class="btn" type="button" (click)="wallet(true)" [disabled]="busy()">Ajouter au portefeuille</button>
            }
          </section>
        }

        <section class="panel">
          <div class="row between">
            <h2>Dernières opérations</h2>
            <a routerLink="/operations">Tout voir</a>
          </div>
          @if (entries().length === 0) {
            <p class="muted">Aucune opération sur ce compte.</p>
          } @else {
            <table>
              <tbody>
                @for (e of entries(); track e.id) {
                  <tr>
                    <td>{{ label(e) }}<div class="muted small">{{ date(e.createdAt) }}</div></td>
                    <td class="right">
                      <span class="amount" [class.neg]="effect(e) < 0" [class.pos]="effect(e) > 0">{{ signed(effect(e)) }}</span>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          }
        </section>
      }

      <dialog #confirm aria-labelledby="confirm-title">
        <h2 id="confirm-title">Faire opposition ?</h2>
        <p>
          La carte sera bloquée immédiatement et plus aucun paiement ne sera accepté. Pour la réutiliser, il
          faudra passer par votre agence.
        </p>
        <div class="row">
          <button class="btn danger" type="button" (click)="block()" [disabled]="busy()">Oui, bloquer la carte</button>
          <button class="btn secondary" type="button" (click)="closeConfirm()">Annuler</button>
        </div>
      </dialog>
    </main>
  `,
  styles: `
    .gap-top { margin-top: 1rem; }
    ul.plain { padding-left: 1.1rem; margin: 0.8rem 0 0; }
  `,
})
export class CardDetailPage {
  /** Identifiant de la carte, lu dans l'URL (/cartes/:id). */
  readonly id = input.required<string>();

  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);
  private readonly confirmDialog = viewChild.required<ElementRef<HTMLDialogElement>>('confirm');

  readonly card = signal<Card | null>(null);
  readonly account = signal<Account | null>(null);
  readonly entries = signal<LedgerEntry[]>([]);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly info = signal<string | null>(null);

  readonly typeLabel = computed(() => (this.card() ? CARD_TYPE_LABEL[this.card()!.type] : ''));

  readonly limitsForm = this.fb.nonNullable.group({ perTx: [''], daily: [''], monthly: [''] });
  readonly topUpForm = this.fb.nonNullable.group({ amount: [''] });

  private readonly limitsValue = signal({ perTx: '', daily: '', monthly: '' });

  /** Message d'erreur de saisie des plafonds, ou null si tout est correct. */
  readonly limitsProblem = computed(() => {
    const limits = this.card()?.limits;
    const v = this.limitsValue();
    if (!limits) {
      return null;
    }
    const perTx = parseMoneyToCents(v.perTx);
    const daily = parseMoneyToCents(v.daily);
    const monthly = parseMoneyToCents(v.monthly);
    if (perTx === null || daily === null || monthly === null || perTx < 1) {
      return 'Saisissez des montants valides, par exemple 1500 ou 1500,50.';
    }
    if (perTx > daily || daily > monthly) {
      return 'Il faut : par opération ≤ par jour ≤ par mois.';
    }
    if (perTx > limits.perTxCeilingCents || daily > limits.dailyCeilingCents || monthly > limits.monthlyCeilingCents) {
      return 'Un plafond dépasse le maximum fixé par la banque.';
    }
    return null;
  });

  constructor() {
    this.limitsForm.valueChanges.subscribe((v) =>
      this.limitsValue.set({ perTx: v.perTx ?? '', daily: v.daily ?? '', monthly: v.monthly ?? '' }),
    );
    effect(() => {
      this.load(this.id());
    });
  }

  private load(id: string): void {
    this.error.set(null);
    this.api.card(id).subscribe({
      next: (card) => {
        this.setCard(card);
        forkJoin({ accounts: this.api.accounts() }).subscribe({
          next: ({ accounts }) => {
            const account = accounts.find((a) => a.id === card.accountId) ?? null;
            this.account.set(account);
            if (account) {
              this.api.ledger(account.id, 0, 8).subscribe({
                next: (page) => this.entries.set(page.items),
                error: () => this.entries.set([]),
              });
            }
          },
          error: (err: unknown) => this.error.set(describeError(err)),
        });
      },
      error: (err: unknown) => this.error.set(describeError(err)),
    });
  }

  private setCard(card: Card): void {
    this.card.set(card);
    if (card.limits) {
      this.limitsForm.reset(
        {
          perTx: centsToInput(card.limits.perTxCents),
          daily: centsToInput(card.limits.dailyCents),
          monthly: centsToInput(card.limits.monthlyCents),
        },
        { emitEvent: true },
      );
      this.limitsForm.markAsPristine();
    }
  }

  money(cents: number): string {
    return formatMoney(cents, this.account()?.currency ?? 'MAD');
  }

  signed(cents: number): string {
    return (cents > 0 ? '+' : '') + this.money(cents);
  }

  label(entry: LedgerEntry): string {
    return LEDGER_LABEL[entry.type];
  }

  effect(entry: LedgerEntry): number {
    return ledgerEffectCents(entry);
  }

  date(iso: string): string {
    return new Date(iso).toLocaleString('fr-FR', { dateStyle: 'medium', timeStyle: 'short' });
  }

  activate(): void {
    this.run(this.api.activate(this.id()), 'Carte activée.');
  }

  askBlock(): void {
    this.confirmDialog().nativeElement.showModal();
  }

  closeConfirm(): void {
    this.confirmDialog().nativeElement.close();
  }

  block(): void {
    this.closeConfirm();
    this.run(this.api.block(this.id()), 'Opposition enregistrée : la carte est bloquée.');
  }

  /** Jeton du portefeuille, gardé en mémoire seulement le temps de l'afficher en QR code (jamais stocké). */
  readonly walletToken = signal<string | null>(null);
  readonly copied = signal(false);
  readonly qrImage = computed(() => {
    const token = this.walletToken();
    if (!token) {
      return '';
    }
    const qr = qrcode(0, 'M');
    qr.addData(token);
    qr.make();
    return qr.createDataURL(5, 4);
  });

  wallet(add: boolean): void {
    this.hideToken();
    if (!add) {
      this.run(this.api.removeFromWallet(this.id()), 'Carte retirée du portefeuille.');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.info.set(null);
    this.api.addToWallet(this.id()).subscribe({
      next: (enrollment) => {
        this.busy.set(false);
        this.setCard(enrollment.card);
        this.walletToken.set(enrollment.walletToken);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  hideToken(): void {
    this.walletToken.set(null);
    this.copied.set(false);
  }

  copyToken(token: string): void {
    void navigator.clipboard?.writeText(token).then(() => this.copied.set(true));
  }

  saveLimits(): void {
    if (this.limitsProblem() !== null) {
      return;
    }
    const v = this.limitsForm.getRawValue();
    this.run(
      this.api.updateLimits(this.id(), {
        perTxCents: parseMoneyToCents(v.perTx)!,
        dailyCents: parseMoneyToCents(v.daily)!,
        monthlyCents: parseMoneyToCents(v.monthly)!,
      }),
      'Plafonds mis à jour.',
    );
  }

  topUp(): void {
    const cents = parseMoneyToCents(this.topUpForm.getRawValue().amount);
    if (cents === null || cents < 1) {
      this.error.set('Saisissez un montant valide, par exemple 150 ou 150,50.');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.api.topUp(this.id(), cents).subscribe({
      next: (account) => {
        this.busy.set(false);
        this.account.set(account);
        this.info.set('Carte rechargée.');
        this.topUpForm.reset({ amount: '' });
        this.api.ledger(account.id, 0, 8).subscribe((page) => this.entries.set(page.items));
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  private run(call: import('rxjs').Observable<Card>, success: string): void {
    this.busy.set(true);
    this.error.set(null);
    this.info.set(null);
    call.subscribe({
      next: (card) => {
        this.busy.set(false);
        this.setCard(card);
        this.info.set(success);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }
}
