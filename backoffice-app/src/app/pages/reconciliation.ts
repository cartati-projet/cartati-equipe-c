import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api.service';
import { describeError } from '../core/errors';
import { DISCREPANCY_KIND_LABEL, DISCREPANCY_STATUS_LABEL, RECON_STATUS_LABEL, formatDateTime } from '../core/labels';
import { Discrepancy, DiscrepancyStatus, ReconBatch, ReconRun } from '../core/models';
import { formatMoney } from '../core/money';
import { shortId } from '../core/short-id';

/** Réconciliation de la banque émettrice : lots reçus du switch, comparaisons et écarts à clore. */
@Component({
  selector: 'app-reconciliation',
  imports: [FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <div class="page-head">
        <div>
          <h1>Réconciliation</h1>
          <p class="muted">
            La banque compare le fichier de compensation du switch avec son propre journal. Chaque différence est un écart à expliquer, puis à clore.
          </p>
        </div>
      </div>

      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }
      @if (notice()) {
        <div class="alert ok" role="status">{{ notice() }}</div>
      }

      <section class="panel">
        <h2>Lots reçus</h2>
        @if (loading()) {
          <p class="muted">Chargement…</p>
        } @else if (batches().length === 0) {
          <p class="muted">Aucun lot reçu. Le lot arrive quand le switch envoie la compensation (voir la page Compensation).</p>
        } @else {
          <table>
            <thead>
              <tr><th>Date</th><th class="right">Opérations</th><th>État</th><th class="right">Écarts ouverts</th><th></th></tr>
            </thead>
            <tbody>
              @for (b of batches(); track b.batchId) {
                <tr [class.selected]="selected()?.batchId === b.batchId">
                  <td>{{ b.businessDate }}</td>
                  <td class="right">{{ b.itemCount }}</td>
                  <td>
                    <span class="chip" [class.ACTIVE]="b.status === 'RECONCILED'" [class.BLOCKED]="b.status === 'FAILED'">
                      {{ statusLabel[b.status] }}
                    </span>
                    @if (b.failureReason) { <div class="small field-error">{{ b.failureReason }}</div> }
                  </td>
                  <td class="right"><strong [class.neg]="b.openDiscrepancies > 0">{{ b.openDiscrepancies }}</strong></td>
                  <td class="right"><button class="btn secondary small" type="button" (click)="select(b)">Détails</button></td>
                </tr>
              }
            </tbody>
          </table>
        }
      </section>

      @if (selected(); as b) {
        <section class="panel">
          <div class="row between">
            <h2>Lot du {{ b.businessDate }}</h2>
            <button class="btn small" type="button" [disabled]="busy()" (click)="reconcile(b)">Relancer la comparaison</button>
          </div>

          @for (r of runs(); track r.id) {
            <div class="run">
              <div class="small muted">Comparaison du {{ date(r.startedAt) }}</div>
              <div class="grid cols-2">
                <div>
                  Opérations : {{ r.matchedOperations }} rapprochées sur {{ r.clearingOperations }} (switch) / {{ r.issuerOperations }} (banque)
                  — <strong>{{ r.discrepancies }} écart(s)</strong>
                </div>
                <div>
                  Captures : switch {{ money(r.clearingCaptureCents) }}, banque {{ money(r.issuerCaptureCents) }},
                  différence <strong>{{ money(r.captureDifferenceCents) }}</strong><br />
                  Remboursements : switch {{ money(r.clearingRefundCents) }}, banque {{ money(r.issuerRefundCents) }},
                  différence <strong>{{ money(r.refundDifferenceCents) }}</strong>
                </div>
              </div>
            </div>
          } @empty {
            <p class="muted">Aucune comparaison enregistrée pour ce lot.</p>
          }

          <h3>Écarts</h3>
          <div class="row filter">
            <label for="f-status" class="sr-only">Filtrer par état</label>
            <select id="f-status" [ngModel]="filter()" (ngModelChange)="setFilter($event)">
              <option value="OPEN">Ouverts</option>
              <option value="RESOLVED">Clos</option>
              <option value="AUTO_CLEARED">Disparus (auto)</option>
              <option value="">Tous</option>
            </select>
          </div>
          @if (discrepancies().length === 0) {
            <p class="muted">Aucun écart avec ce filtre.</p>
          } @else {
            <table>
              <thead><tr><th>Transaction</th><th>Nature</th><th class="right">Switch</th><th class="right">Banque</th><th>État</th><th></th></tr></thead>
              <tbody>
                @for (d of discrepancies(); track d.id) {
                  <tr>
                    <td>
                      <a [routerLink]="['/switch']" [queryParams]="{ tx: d.transactionId }" class="mono small" [title]="d.transactionId">{{ shortId(d.transactionId) }}</a>
                      <div class="small muted">{{ d.type === 'CAPTURE' ? 'Capture' : 'Remboursement' }}</div>
                    </td>
                    <td>{{ kindLabel[d.kind] }}<div class="small muted">{{ d.detail ?? '' }}</div></td>
                    <td class="right amount">{{ d.clearingAmountCents === null ? '—' : money(d.clearingAmountCents) }}</td>
                    <td class="right amount">{{ d.issuerAmountCents === null ? '—' : money(d.issuerAmountCents) }}</td>
                    <td>
                      {{ discrepancyStatus[d.status] }}
                      @if (d.resolutionNote) { <div class="small muted">« {{ d.resolutionNote }} »</div> }
                    </td>
                    <td class="right">
                      @if (d.status === 'OPEN') {
                        <button class="btn secondary small" type="button" (click)="startResolve(d)">Clore</button>
                      }
                    </td>
                  </tr>
                  @if (resolving()?.id === d.id) {
                    <tr>
                      <td colspan="6">
                        <div class="row">
                          <input type="text" [ngModel]="note()" (ngModelChange)="note.set($event)" maxlength="500"
                            aria-label="Justification" placeholder="Justification obligatoire (500 caractères maximum)" />
                          <button class="btn small" type="button" [disabled]="!note().trim() || busy()" (click)="resolve(d)">Clore l'écart</button>
                          <button class="btn secondary small" type="button" (click)="resolving.set(null)">Annuler</button>
                        </div>
                      </td>
                    </tr>
                  }
                }
              </tbody>
            </table>
          }
        </section>
      }
    </main>
  `,
  styles: `
    tr.selected { background: #eef4fb; }
    .neg { color: var(--danger); }
    .run { border: 1px solid var(--line); border-radius: 10px; padding: 0.7rem 0.9rem; margin-bottom: 0.7rem; }
    .filter select { width: auto; }
    td input { flex: 1 1 260px; width: auto; }
  `,
})
export class ReconciliationPage implements OnInit {
  private readonly api = inject(ApiService);

  readonly statusLabel = RECON_STATUS_LABEL;
  readonly kindLabel = DISCREPANCY_KIND_LABEL;
  readonly discrepancyStatus = DISCREPANCY_STATUS_LABEL;
  readonly money = formatMoney;
  readonly date = formatDateTime;
  readonly shortId = shortId;

  readonly batches = signal<ReconBatch[]>([]);
  readonly selected = signal<ReconBatch | null>(null);
  readonly runs = signal<ReconRun[]>([]);
  readonly discrepancies = signal<Discrepancy[]>([]);
  readonly filter = signal<DiscrepancyStatus | ''>('OPEN');
  readonly resolving = signal<Discrepancy | null>(null);
  readonly note = signal('');

  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly notice = signal<string | null>(null);

  ngOnInit(): void {
    this.loadBatches();
  }

  loadBatches(): void {
    this.api.reconBatches().subscribe({
      next: (page) => {
        this.batches.set(page.items);
        this.loading.set(false);
      },
      error: (err: unknown) => {
        this.error.set(describeError(err));
        this.loading.set(false);
      },
    });
  }

  select(batch: ReconBatch): void {
    this.selected.set(batch);
    this.resolving.set(null);
    this.notice.set(null);
    this.api.reconRuns(batch.batchId).subscribe({
      next: (runs) => this.runs.set(runs),
      error: (err: unknown) => this.error.set(describeError(err)),
    });
    this.loadDiscrepancies();
  }

  setFilter(value: DiscrepancyStatus | ''): void {
    this.filter.set(value);
    this.loadDiscrepancies();
  }

  private loadDiscrepancies(): void {
    const batch = this.selected();
    if (!batch) {
      return;
    }
    const status = this.filter();
    this.api.discrepancies({ batchId: batch.batchId, status: status || undefined }).subscribe({
      next: (page) => this.discrepancies.set(page.items),
      error: (err: unknown) => this.error.set(describeError(err)),
    });
  }

  reconcile(batch: ReconBatch): void {
    this.busy.set(true);
    this.error.set(null);
    this.api.reconcile(batch.batchId).subscribe({
      next: (updated) => {
        this.busy.set(false);
        this.notice.set(`Comparaison relancée : ${updated.openDiscrepancies} écart(s) ouvert(s).`);
        this.loadBatches();
        this.select(updated);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  startResolve(d: Discrepancy): void {
    this.note.set('');
    this.resolving.set(d);
  }

  resolve(d: Discrepancy): void {
    const text = this.note().trim();
    if (!text) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.api.resolveDiscrepancy(d.id, text).subscribe({
      next: () => {
        this.busy.set(false);
        this.resolving.set(null);
        this.notice.set('Écart clos.');
        this.loadDiscrepancies();
        this.loadBatches();
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }
}
