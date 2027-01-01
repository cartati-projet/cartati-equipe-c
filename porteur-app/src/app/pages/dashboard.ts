import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { ApiService } from '../core/api.service';
import { describeError, errorCode } from '../core/errors';
import { ACCOUNT_KIND_LABEL } from '../core/labels';
import { formatMoney } from '../core/money';
import { Account, Card, Holder } from '../core/models';
import { CardVisual } from '../shared/card-visual';

@Component({
  selector: 'app-dashboard',
  imports: [RouterLink, CardVisual],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <div class="page-head">
        <div>
          <h1>Bonjour{{ holder() ? ', ' + holder()!.fullName : '' }}</h1>
          <p class="muted">Vos comptes et vos cartes en un coup d'œil.</p>
        </div>
        <a class="btn accent" routerLink="/cartes-virtuelles/nouvelle">Créer une carte virtuelle</a>
      </div>

      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }
      @if (loading()) {
        <p class="muted">Chargement…</p>
      }

      @if (!loading() && !noProfile()) {
        <h2>Mes comptes</h2>
        <div class="grid cols-2">
          @for (account of accounts(); track account.id) {
            <section class="panel">
              <div class="muted small">{{ kindLabel(account.kind) }}</div>
              <div class="big-amount">{{ money(account.availableCents, account.currency) }}</div>
              <div class="muted small">disponible</div>
              <hr />
              <div class="row between small">
                <span>Solde</span><span class="amount">{{ money(account.balanceCents, account.currency) }}</span>
              </div>
              <div class="row between small">
                <span>Réservé (paiements en cours)</span>
                <span class="amount">{{ money(account.reservedCents, account.currency) }}</span>
              </div>
            </section>
          } @empty {
            <p class="muted">Aucun compte pour le moment.</p>
          }
        </div>

        <h2 class="gap-top">Mes cartes</h2>
        <div class="grid cards">
          @for (card of cards(); track card.id) {
            <a class="card-link" [routerLink]="['/cartes', card.id]" [attr.aria-label]="'Ouvrir la carte ' + card.maskedNumber">
              <app-card-visual [card]="card" />
            </a>
          } @empty {
            <p class="muted">Aucune carte. Votre agence peut vous en remettre une.</p>
          }
        </div>
        @if (toActivate() > 0) {
          <div class="alert warn gap-top" role="status">
            {{ toActivate() }} carte(s) à activer : ouvrez la carte puis appuyez sur « Activer ».
          </div>
        }
      }
    </main>
  `,
  styles: `
    .gap-top { margin-top: 1.5rem; }
    hr { border: 0; border-top: 1px solid var(--line); margin: 0.8rem 0; }
    .card-link { text-decoration: none; display: block; border-radius: 16px; }
    .card-link:hover app-card-visual { filter: brightness(1.05); }
  `,
})
export class DashboardPage implements OnInit {
  private readonly api = inject(ApiService);

  readonly holder = signal<Holder | null>(null);
  readonly accounts = signal<Account[]>([]);
  readonly cards = signal<Card[]>([]);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly noProfile = signal(false);

  readonly toActivate = computed(() => this.cards().filter((c) => c.status === 'INACTIVE').length);

  ngOnInit(): void {
    forkJoin({ holder: this.api.me(), accounts: this.api.accounts(), cards: this.api.cards() }).subscribe({
      next: ({ holder, accounts, cards }) => {
        this.holder.set(holder);
        this.accounts.set(accounts);
        this.cards.set(cards);
        this.loading.set(false);
      },
      error: (err: unknown) => {
        this.loading.set(false);
        this.noProfile.set(errorCode(err) === 'HOLDER_NOT_FOUND');
        this.error.set(describeError(err));
      },
    });
  }

  money(cents: number, currency: string): string {
    return formatMoney(cents, currency);
  }

  kindLabel(kind: Account['kind']): string {
    return ACCOUNT_KIND_LABEL[kind];
  }
}
