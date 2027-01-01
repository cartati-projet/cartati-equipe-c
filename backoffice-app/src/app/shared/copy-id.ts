import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { shortId } from '../core/short-id';

/** Affiche un identifiant raccourci ; le texte complet est au survol, et un clic le copie dans le presse-papiers. */
@Component({
  selector: 'app-id',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<button type="button" class="id" [title]="'Copier : ' + value()" (click)="copy()">{{ short() }}</button
    >@if (copied()) {<span class="copied">copié</span>}`,
  styles: `
    .id { background: none; border: 0; padding: 0; font: inherit; font-family: ui-monospace, monospace; font-size: 0.85em;
      color: var(--muted); cursor: copy; text-decoration: underline dotted; }
    .id:hover { color: var(--navy); }
    .copied { margin-left: 0.4rem; font-size: 0.75rem; color: var(--ok); font-weight: 700; }
  `,
})
export class CopyId {
  readonly value = input.required<string>();
  readonly short = computed(() => shortId(this.value()));
  readonly copied = signal(false);

  async copy(): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.value());
      this.copied.set(true);
      setTimeout(() => this.copied.set(false), 1500);
    } catch {
      // Presse-papiers refusé : l'identifiant complet reste lisible au survol.
    }
  }
}
