import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { ApiService } from '../core/api.service';
import { describeError } from '../core/errors';
import { ACCOUNT_KIND_LABEL, LEDGER_LABEL, ledgerEffectCents } from '../core/labels';
import { formatMoney } from '../core/money';
import { Account, LedgerEntry } from '../core/models';

@Component({
  selector: 'app-operations',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <h1>Mes opérations</h1>
      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }
      @if (accounts().length > 0) {
        <div class="field" style="max-width: 360px">
          <label for="account">Compte</label>
          <select id="account" (change)="choose($any($event.target).value)">
            @for (a of accounts(); track a.id) {
              <option [value]="a.id" [selected]="a.id === selectedId()">{{ kind(a) }} · {{ money(a.availableCents) }} disponibles</option>
            }
          </select>
        </div>
      }
      <section class="panel">
        @if (!loading() && entries().length === 0) {
          <p class="muted">Aucune opération sur ce compte.</p>
        } @else {
          <table>
            <thead>
              <tr><th>Opération</th><th class="right">Montant</th></tr>
            </thead>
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
        @if (loading()) {
          <p class="muted">Chargement…</p>
        }
        @if (hasMore()) {
          <button class="btn secondary" type="button" (click)="more()" [disabled]="loading()">Voir plus</button>
        }
      </section>
    </main>
  `,
})
export class OperationsPage implements OnInit {
  private readonly api = inject(ApiService);

  readonly accounts = signal<Account[]>([]);
  readonly selectedId = signal<string | null>(null);
  readonly entries = signal<LedgerEntry[]>([]);
  readonly total = signal(0);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  private page = 0;

  readonly hasMore = computed(() => this.entries().length < this.total());
  private readonly currency = computed(() => this.accounts().find((a) => a.id === this.selectedId())?.currency ?? 'MAD');

  ngOnInit(): void {
    this.api.accounts().subscribe({
      next: (accounts) => {
        this.accounts.set(accounts);
        if (accounts.length > 0) {
          this.choose(accounts[0].id);
        }
      },
      error: (err: unknown) => this.error.set(describeError(err)),
    });
  }

  choose(id: string): void {
    this.selectedId.set(id);
    this.page = 0;
    this.entries.set([]);
    this.total.set(0);
    this.load();
  }

  more(): void {
    this.page += 1;
    this.load();
  }

  private load(): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    this.api.ledger(id, this.page, 20).subscribe({
      next: (result) => {
        this.loading.set(false);
        this.total.set(result.totalItems);
        this.entries.update((current) => [...current, ...result.items]);
      },
      error: (err: unknown) => {
        this.loading.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  kind(a: Account): string {
    return ACCOUNT_KIND_LABEL[a.kind];
  }

  money(cents: number): string {
    return formatMoney(cents, this.currency());
  }

  signed(cents: number): string {
    return (cents > 0 ? '+' : '') + this.money(cents);
  }

  label(e: LedgerEntry): string {
    return LEDGER_LABEL[e.type];
  }

  effect(e: LedgerEntry): number {
    return ledgerEffectCents(e);
  }

  date(iso: string): string {
    return new Date(iso).toLocaleString('fr-FR', { dateStyle: 'medium', timeStyle: 'short' });
  }
}
