import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiService } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { describeError } from '../core/errors';
import { CLEARING_STATUS_LABEL, formatDateTime } from '../core/labels';
import { ClearingBatch } from '../core/models';
import { formatMoney } from '../core/money';

/** Compensation de fin de journée : lots générés par le switch. La génération et le fichier sont réservés à l'administrateur. */
@Component({
  selector: 'app-clearing',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <div class="page-head">
        <div>
          <h1>Compensation</h1>
          <p class="muted">
            Chaque soir, le switch regroupe les captures et remboursements de la journée dans un fichier envoyé à la banque émettrice,
            qui le réconcilie avec son propre journal.
          </p>
        </div>
      </div>

      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }
      @if (notice()) {
        <div class="alert ok" role="status">{{ notice() }}</div>
      }

      @if (auth.isAdmin()) {
        <section class="panel">
          <h2>Générer le lot d'une journée</h2>
          <form class="row" [formGroup]="form" (ngSubmit)="generate()">
            <input type="date" formControlName="date" aria-label="Date comptable" />
            <button class="btn accent" type="submit" [disabled]="form.invalid || busy()">Générer et envoyer</button>
          </form>
          <p class="hint">Un seul lot par date. Les dates sont en UTC.</p>
        </section>
      }

      <section class="panel">
        <h2>Lots</h2>
        @if (loading()) {
          <p class="muted">Chargement…</p>
        } @else if (batches().length === 0) {
          <p class="muted">Aucun lot pour l'instant.</p>
        } @else {
          <table>
            <thead>
              <tr><th>Date</th><th class="right">Opérations</th><th class="right">Captures</th><th class="right">Remboursements</th><th>État</th><th></th></tr>
            </thead>
            <tbody>
              @for (b of batches(); track b.batchId) {
                <tr>
                  <td>{{ b.businessDate }}</td>
                  <td class="right">{{ b.itemCount }}</td>
                  <td class="right amount">{{ money(b.captureTotalCents) }}</td>
                  <td class="right amount">{{ money(b.refundTotalCents) }}</td>
                  <td>
                    <span class="chip" [class.ACTIVE]="b.status === 'SENT'" [class.BLOCKED]="b.status === 'FAILED'" [class.INACTIVE]="b.status === 'CREATED'">
                      {{ statusLabel[b.status] }}
                    </span>
                    @if (b.lastError) { <div class="small field-error">{{ b.lastError }}</div> }
                    <div class="small muted">{{ b.attempts }} envoi(s) — {{ date(b.sentAt) }}</div>
                  </td>
                  <td class="right">
                    @if (auth.isAdmin()) {
                      <button class="btn secondary small" type="button" (click)="download(b)">Fichier CSV</button>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
      </section>
    </main>
  `,
})
export class ClearingPage implements OnInit {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);
  readonly auth = inject(AuthService);

  readonly statusLabel = CLEARING_STATUS_LABEL;
  readonly money = formatMoney;
  readonly date = formatDateTime;

  readonly batches = signal<ClearingBatch[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly notice = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    date: [new Date().toISOString().slice(0, 10), [Validators.required]],
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.clearingBatches().subscribe({
      next: (list) => {
        this.batches.set(list);
        this.loading.set(false);
      },
      error: (err: unknown) => {
        this.error.set(describeError(err));
        this.loading.set(false);
      },
    });
  }

  generate(): void {
    if (this.form.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.notice.set(null);
    this.api.generateClearing(this.form.controls.date.value).subscribe({
      next: (batch) => {
        this.busy.set(false);
        this.notice.set(`Lot du ${batch.businessDate} généré : ${batch.itemCount} opération(s).`);
        this.load();
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  /** Télécharge le fichier de compensation (CSV) du lot. */
  download(batch: ClearingBatch): void {
    this.error.set(null);
    this.api.clearingFile(batch.batchId).subscribe({
      next: (content) => {
        const url = URL.createObjectURL(new Blob([content], { type: 'text/csv;charset=utf-8' }));
        const link = document.createElement('a');
        link.href = url;
        link.download = `compensation-${batch.businessDate}.csv`;
        link.click();
        URL.revokeObjectURL(url);
      },
      error: (err: unknown) => this.error.set(describeError(err)),
    });
  }
}
