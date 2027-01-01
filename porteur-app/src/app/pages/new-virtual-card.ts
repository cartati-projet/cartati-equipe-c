import { ChangeDetectionStrategy, Component, ElementRef, OnInit, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ApiService } from '../core/api.service';
import { describeError } from '../core/errors';
import { formatMoney, groupCardNumber, parseMoneyToCents } from '../core/money';
import { Card, CardCreated } from '../core/models';

/** Durées proposées. 7 jours est le maximum de la banque ; on reste en dessous pour absorber le décalage d'horloge. */
export const DURATIONS = [
  { label: '1 heure', hours: 1 },
  { label: '24 heures', hours: 24 },
  { label: '3 jours', hours: 72 },
  { label: '6 jours', hours: 144 },
];

@Component({
  selector: 'app-new-virtual-card',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <p><a routerLink="/">← Retour</a></p>
      <h1>Nouvelle carte virtuelle</h1>
      <p class="muted">
        Une carte jetable pour payer en ligne en toute sécurité : durée courte, montant plafonné, rattachée à l'une de vos cartes.
      </p>

      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }

      <form class="panel" [formGroup]="form" (ngSubmit)="submit()">
        <div class="field">
          <label for="parent">Carte mère</label>
          <select id="parent" formControlName="parentCardId">
            @for (c of parents(); track c.id) {
              <option [value]="c.id">{{ c.maskedNumber }}</option>
            }
          </select>
          @if (loaded() && parents().length === 0) {
            <div class="field-error">Vous n'avez aucune carte active pouvant servir de carte mère.</div>
          }
        </div>
        <div class="field">
          <label for="duration">Durée de validité</label>
          <select id="duration" formControlName="hours">
            @for (d of durations; track d.hours) {
              <option [value]="d.hours">{{ d.label }}</option>
            }
          </select>
        </div>
        <div class="field">
          <label for="max">Montant maximal par paiement (MAD)</label>
          <input id="max" type="text" inputmode="decimal" formControlName="maxAmount" placeholder="Ex. 500" />
          @if (form.controls.maxAmount.touched && maxCents() === null) {
            <div class="field-error">Saisissez un montant valide, par exemple 500 ou 500,50.</div>
          }
        </div>
        <div class="field">
          <label><input type="checkbox" formControlName="singleUse" /> Usage unique (la carte se ferme après un paiement)</label>
        </div>
        <button class="btn accent" type="submit" [disabled]="busy() || form.invalid || maxCents() === null">
          {{ busy() ? 'Création…' : 'Créer la carte' }}
        </button>
      </form>

      <dialog #reveal aria-labelledby="reveal-title" (cancel)="$event.preventDefault()">
        <h2 id="reveal-title">Votre carte virtuelle</h2>
        <div class="alert warn">
          Notez ces informations maintenant : le numéro complet et le code de sécurité <strong>ne seront plus jamais affichés</strong>.
        </div>
        @if (created(); as c) {
          <dl>
            <dt>Numéro</dt>
            <dd class="mono big">{{ number(c) }}</dd>
            <dt>Expiration</dt>
            <dd class="mono">{{ expiry(c.card) }}</dd>
            <dt>Code de sécurité (CVV)</dt>
            <dd class="mono big">{{ c.cvv }}</dd>
            <dt>Plafond par paiement</dt>
            <dd>{{ c.card.maxAmountCents !== null ? money(c.card.maxAmountCents) : '' }}</dd>
          </dl>
          <div class="row">
            <button class="btn secondary" type="button" (click)="copy(c)">{{ copied() ? 'Copié' : 'Copier le numéro' }}</button>
            <button class="btn" type="button" (click)="done(c.card)">J'ai noté mes informations</button>
          </div>
        }
      </dialog>
    </main>
  `,
  styles: `
    dl { margin: 0 0 1rem; }
    dt { color: var(--muted); font-size: 0.8rem; text-transform: uppercase; margin-top: 0.7rem; }
    dd { margin: 0.15rem 0 0; font-weight: 600; }
    .big { font-size: 1.25rem; }
  `,
})
export class NewVirtualCardPage implements OnInit {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('reveal');

  readonly durations = DURATIONS;
  readonly parents = signal<Card[]>([]);
  readonly loaded = signal(false);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly copied = signal(false);
  /** Gardé en mémoire le temps de l'affichage seulement ; effacé dès que la fenêtre est refermée. */
  readonly created = signal<CardCreated | null>(null);

  readonly form = this.fb.nonNullable.group({
    parentCardId: ['', Validators.required],
    hours: ['24', Validators.required],
    maxAmount: ['', Validators.required],
    singleUse: [false],
  });

  private readonly maxValue = signal('');

  constructor() {
    this.form.controls.maxAmount.valueChanges.subscribe((v) => this.maxValue.set(v));
  }

  maxCents(): number | null {
    const cents = parseMoneyToCents(this.maxValue());
    return cents !== null && cents >= 1 ? cents : null;
  }

  ngOnInit(): void {
    this.api.cards().subscribe({
      next: (cards) => {
        const parents = cards.filter((c) => c.type !== 'VIRTUAL' && c.status === 'ACTIVE');
        this.parents.set(parents);
        this.loaded.set(true);
        if (parents.length > 0) {
          this.form.controls.parentCardId.setValue(parents[0].id);
        }
      },
      error: (err: unknown) => {
        this.loaded.set(true);
        this.error.set(describeError(err));
      },
    });
  }

  submit(): void {
    const max = this.maxCents();
    if (this.form.invalid || max === null || this.busy()) {
      return;
    }
    const v = this.form.getRawValue();
    const validUntil = new Date(Date.now() + Number(v.hours) * 3600_000).toISOString();
    this.busy.set(true);
    this.error.set(null);
    this.api
      .createVirtualCard({ type: 'VIRTUAL', parentCardId: v.parentCardId, validUntil, maxAmountCents: max, singleUse: v.singleUse })
      .subscribe({
        next: (result) => {
          this.busy.set(false);
          this.created.set(result);
          this.dialog().nativeElement.showModal();
        },
        error: (err: unknown) => {
          this.busy.set(false);
          this.error.set(describeError(err));
        },
      });
  }

  number(c: CardCreated): string {
    return groupCardNumber(c.number);
  }

  expiry(card: Card): string {
    return String(card.expiryMonth).padStart(2, '0') + '/' + String(card.expiryYear % 100).padStart(2, '0');
  }

  money(cents: number): string {
    return formatMoney(cents);
  }

  copy(c: CardCreated): void {
    void navigator.clipboard?.writeText(c.number).then(() => this.copied.set(true));
  }

  done(card: Card): void {
    this.dialog().nativeElement.close();
    // Numéro complet et CVV effacés de la mémoire de l'application.
    this.created.set(null);
    this.copied.set(false);
    void this.router.navigate(['/cartes', card.id]);
  }
}
