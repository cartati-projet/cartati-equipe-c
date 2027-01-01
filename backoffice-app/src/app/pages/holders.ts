import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api.service';
import { describeError } from '../core/errors';
import { Holder } from '../core/models';

/** Liste des porteurs de carte de la banque, avec recherche par nom. */
@Component({
  selector: 'app-holders',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <div class="page-head">
        <div>
          <h1>Porteurs et cartes</h1>
          <p class="muted">Choisissez un porteur pour voir ses comptes et ses cartes, bloquer ou débloquer une carte.</p>
        </div>
        <a class="btn accent" routerLink="/nouveau-client">Nouveau client</a>
      </div>

      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }

      <section class="panel">
        <div class="field">
          <label for="search">Rechercher par nom</label>
          <input id="search" type="text" [value]="query()" (input)="query.set($any($event.target).value)" />
        </div>
        @if (loading()) {
          <p class="muted">Chargement…</p>
        } @else if (filtered().length === 0) {
          <p class="muted">
            Aucun porteur{{ query() ? ' pour cette recherche' : '' }}. Un porteur est créé avec « Nouveau client ».
          </p>
        } @else {
          <table>
            <thead>
              <tr><th>Nom</th><th></th></tr>
            </thead>
            <tbody>
              @for (h of filtered(); track h.id) {
                <tr>
                  <td>{{ h.fullName }}</td>
                  <td class="right"><a class="btn secondary small" [routerLink]="['/porteurs', h.id]">Ouvrir</a></td>
                </tr>
              }
            </tbody>
          </table>
        }
      </section>
    </main>
  `,
})
export class HoldersPage implements OnInit {
  private readonly api = inject(ApiService);

  readonly holders = signal<Holder[]>([]);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly query = signal('');

  readonly filtered = computed(() => {
    const q = this.query().trim().toLowerCase();
    return q ? this.holders().filter((h) => h.fullName.toLowerCase().includes(q)) : this.holders();
  });

  ngOnInit(): void {
    this.api.holders().subscribe({
      next: (list) => {
        this.holders.set(list);
        this.loading.set(false);
      },
      error: (err: unknown) => {
        this.error.set(describeError(err));
        this.loading.set(false);
      },
    });
  }
}
