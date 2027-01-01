import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { formatMoney } from '../core/money';
import { OtpMessage } from '../core/models';
import { OtpService } from '../core/otp.service';

/**
 * Codes de confirmation des paiements en ligne (équivalent du SMS). Le porteur lit le code ici et le saisit sur le site
 * du commerçant. Chaque code expire ; le compte à rebours est calculé côté navigateur à partir de la date d'expiration.
 */
@Component({
  selector: 'app-messages',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <h1>Codes de confirmation</h1>
      <p class="muted">
        Quand vous payez en ligne, la banque vous envoie un code ici. Ne le communiquez jamais à un tiers : il ne sert
        qu'à valider votre propre paiement.
      </p>
      @for (m of visible(); track m.transactionId) {
        <section class="panel">
          <div class="row between">
            <div>
              <div class="muted small">Paiement de {{ money(m) }} avec la carte {{ m.cardMasked }}</div>
              <div class="code mono" aria-label="Code de confirmation">{{ spaced(m.code) }}</div>
            </div>
            <div class="small" [class.soon]="left(m) < 60">Expire dans {{ remaining(m) }}</div>
          </div>
        </section>
      } @empty {
        <div class="panel muted">Aucun code en attente.</div>
      }
    </main>
  `,
  styles: `
    .code { font-size: 2.2rem; font-weight: 800; letter-spacing: 0.25em; color: var(--navy); }
    .soon { color: var(--danger); font-weight: 700; }
  `,
})
export class MessagesPage implements OnInit, OnDestroy {
  private readonly otp = inject(OtpService);
  private timer: ReturnType<typeof setInterval> | null = null;
  private readonly now = signal(Date.now());

  /** Seulement les codes encore valables à l'instant courant. */
  visible = () => this.otp.messages().filter((m) => this.left(m) > 0);

  ngOnInit(): void {
    this.otp.refresh();
    this.timer = setInterval(() => this.now.set(Date.now()), 1000);
  }

  ngOnDestroy(): void {
    if (this.timer) {
      clearInterval(this.timer);
    }
  }

  left(m: OtpMessage): number {
    return Math.floor((new Date(m.expiresAt).getTime() - this.now()) / 1000);
  }

  remaining(m: OtpMessage): string {
    const s = Math.max(0, this.left(m));
    return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
  }

  spaced(code: string): string {
    return code.split('').join(' ');
  }

  money(m: OtpMessage): string {
    return formatMoney(m.amountCents, m.currency);
  }
}
