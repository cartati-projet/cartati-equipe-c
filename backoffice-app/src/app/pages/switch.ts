import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiService } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { describeError } from '../core/errors';
import { FAULT_LABEL, SWITCH_STATUS_LABEL, formatDateTime } from '../core/labels';
import { FaultMode, FaultSetting, JournalEntry } from '../core/models';

const UUID = /^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/;

/** Switch : journal d'une transaction (agent et administrateur) et mode panne (administrateur seulement). */
@Component({
  selector: 'app-switch',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <div class="page-head">
        <div>
          <h1>Switch</h1>
          <p class="muted">Le switch est le réseau interbancaire : il route chaque demande de l'acquéreur vers la banque émettrice.</p>
        </div>
      </div>

      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }

      @if (auth.isAdmin()) {
        <section class="panel">
          <h2>Mode panne</h2>
          <p class="muted">
            Simule une panne du réseau pour la démonstration : tous les paiements passent par ce mode tant qu'il n'est pas remis à « Aucune panne ».
          </p>
          @if (fault(); as f) {
            <div class="alert" [class.ok]="f.mode === 'NONE'" [class.warn]="f.mode !== 'NONE'" role="status">
              Mode actuel : <strong>{{ faultLabel[f.mode] }}</strong>
              @if (f.mode === 'SLOW') { ({{ f.delayMs }} ms de retard) }
            </div>
          }
          <form class="row" [formGroup]="faultForm" (ngSubmit)="applyFault()">
            <select formControlName="mode" aria-label="Mode de panne">
              @for (m of modes; track m) {
                <option [value]="m">{{ faultLabel[m] }}</option>
              }
            </select>
            @if (faultForm.controls.mode.value === 'SLOW') {
              <input type="number" formControlName="delayMs" min="0" max="30000" aria-label="Retard en millisecondes" />
              <span class="muted small">ms (0 à 30 000)</span>
            }
            <button class="btn" type="submit" [disabled]="faultForm.invalid || busy()">Appliquer</button>
            <button class="btn secondary" type="button" [disabled]="busy()" (click)="reset()">Remettre à zéro</button>
          </form>
        </section>
      }

      <section class="panel">
        <h2>Journal d'une transaction</h2>
        <p class="muted">
          Collez l'identifiant d'une transaction (visible dans « Mes transactions » du commerçant ou dans un écart de réconciliation).
        </p>
        <form class="row" [formGroup]="journalForm" (ngSubmit)="search()">
          <input type="text" formControlName="tx" aria-label="Identifiant de transaction" placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx" />
          <button class="btn" type="submit" [disabled]="journalForm.invalid || busy()">Afficher</button>
        </form>
        @if (journal(); as entries) {
          @if (entries.length === 0) {
            <p class="muted">Aucune étape enregistrée pour cette transaction.</p>
          } @else {
            <table>
              <thead><tr><th>Heure</th><th>Étape</th><th>Statut</th><th class="right">Durée</th><th>Détail</th></tr></thead>
              <tbody>
                @for (e of entries; track $index) {
                  <tr>
                    <td>{{ date(e.at) }}</td>
                    <td><strong>{{ e.step }}</strong></td>
                    <td>{{ e.status ? statusLabel[e.status] : '—' }}</td>
                    <td class="right mono">{{ e.durationMs }} ms</td>
                    <td class="small">{{ e.detail ?? '' }}</td>
                  </tr>
                }
              </tbody>
            </table>
          }
        }
      </section>
    </main>
  `,
})
export class SwitchPage implements OnInit {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);
  readonly auth = inject(AuthService);

  /** Transaction préremplie quand on arrive depuis la réconciliation (?tx=…). */
  readonly tx = input<string>();

  readonly modes: FaultMode[] = ['NONE', 'SLOW', 'UNAVAILABLE', 'LOST_RESPONSE', 'DUPLICATE'];
  readonly faultLabel = FAULT_LABEL;
  readonly statusLabel = SWITCH_STATUS_LABEL;
  readonly date = formatDateTime;

  readonly fault = signal<FaultSetting | null>(null);
  readonly journal = signal<JournalEntry[] | null>(null);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  readonly faultForm = this.fb.nonNullable.group({
    mode: ['NONE' as FaultMode],
    delayMs: [2000, [Validators.min(0), Validators.max(30000)]],
  });
  readonly journalForm = this.fb.nonNullable.group({
    tx: ['', [Validators.required, Validators.pattern(UUID)]],
  });

  ngOnInit(): void {
    if (this.auth.isAdmin()) {
      this.api.faultMode().subscribe({
        next: (f) => {
          this.fault.set(f);
          this.faultForm.patchValue({ mode: f.mode, delayMs: f.delayMs || 2000 });
        },
        error: (err: unknown) => this.error.set(describeError(err)),
      });
    }
    const initial = this.tx();
    if (initial) {
      this.journalForm.setValue({ tx: initial });
      this.search();
    }
  }

  applyFault(): void {
    const v = this.faultForm.getRawValue();
    this.setFault(v.mode, v.mode === 'SLOW' ? v.delayMs : 0);
  }

  reset(): void {
    this.faultForm.patchValue({ mode: 'NONE' });
    this.setFault('NONE', 0);
  }

  private setFault(mode: FaultMode, delayMs: number): void {
    this.busy.set(true);
    this.error.set(null);
    this.api.setFaultMode(mode, delayMs).subscribe({
      next: (f) => {
        this.busy.set(false);
        this.fault.set(f);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(describeError(err));
      },
    });
  }

  search(): void {
    if (this.journalForm.invalid) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.api.journal(this.journalForm.controls.tx.value.trim()).subscribe({
      next: (entries) => {
        this.busy.set(false);
        this.journal.set(entries);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.journal.set(null);
        this.error.set(describeError(err));
      },
    });
  }
}
