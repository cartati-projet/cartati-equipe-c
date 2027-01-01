import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { CARD_STATUS_LABEL, CARD_TYPE_LABEL } from '../core/labels';
import { groupMasked } from '../core/money';
import { Card } from '../core/models';

/** Représentation d'une carte. N'affiche que le numéro MASQUÉ renvoyé par l'API. */
@Component({
  selector: 'app-card-visual',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="visual" [class]="'visual ' + card().type + ' ' + card().status">
      <div class="top">
        <span>{{ typeLabel() }}</span>
        <span class="state">{{ statusLabel() }}</span>
      </div>
      <div class="number mono">{{ number() }}</div>
      <div class="bottom">
        <span class="mono">{{ expiry() }}</span>
        @if (card().walletActive) {
          <span class="wallet">Portefeuille mobile</span>
        }
      </div>
    </div>
  `,
  styles: `
    .visual { border-radius: 16px; color: #fff; padding: 1rem 1.1rem; min-height: 150px; display: flex;
      flex-direction: column; justify-content: space-between; background: linear-gradient(135deg, #0b2545, #1d4e89);
      box-shadow: 0 8px 22px rgba(11, 37, 69, 0.25); }
    .visual.PREPAID { background: linear-gradient(135deg, #0b7a6f, #12b3a1); }
    .visual.VIRTUAL { background: linear-gradient(135deg, #4a3c9e, #7b6be0); border: 2px dashed rgba(255, 255, 255, 0.55); }
    .visual.BLOCKED, .visual.EXPIRED, .visual.CLOSED { background: linear-gradient(135deg, #5c6470, #8b95a3); }
    .top, .bottom { display: flex; justify-content: space-between; font-size: 0.85rem; opacity: 0.95; }
    .state { background: rgba(255, 255, 255, 0.22); padding: 0.05rem 0.6rem; border-radius: 999px; font-weight: 700; }
    .number { font-size: 1.25rem; letter-spacing: 0.12em; }
    .wallet { font-weight: 600; }
  `,
})
export class CardVisual {
  readonly card = input.required<Card>();

  readonly typeLabel = computed(() => CARD_TYPE_LABEL[this.card().type]);
  readonly statusLabel = computed(() => CARD_STATUS_LABEL[this.card().status]);
  readonly number = computed(() => groupMasked(this.card().maskedNumber));
  readonly expiry = computed(() => {
    const c = this.card();
    if (c.type === 'VIRTUAL' && c.validUntil) {
      return 'Valable jusqu’au ' + new Date(c.validUntil).toLocaleString('fr-FR', {
        day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit',
      });
    }
    return 'Exp. ' + String(c.expiryMonth).padStart(2, '0') + '/' + String(c.expiryYear % 100).padStart(2, '0');
  });
}
