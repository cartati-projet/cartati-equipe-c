import { Injectable, OnDestroy, computed, inject, signal } from '@angular/core';
import { ApiService } from './api.service';
import { OtpMessage } from './models';

/**
 * Interroge régulièrement les codes de confirmation en attente (équivalent du SMS reçu pour un paiement en ligne).
 * Les codes ne sont gardés qu'en mémoire, jamais écrits dans le stockage du navigateur ni dans la console.
 */
@Injectable({ providedIn: 'root' })
export class OtpService implements OnDestroy {
  private readonly api = inject(ApiService);
  private timer: ReturnType<typeof setInterval> | null = null;

  readonly messages = signal<OtpMessage[]>([]);
  readonly count = computed(() => this.messages().length);

  start(intervalMs = 4000): void {
    if (this.timer) {
      return;
    }
    this.refresh();
    this.timer = setInterval(() => this.refresh(), intervalMs);
  }

  stop(): void {
    if (this.timer) {
      clearInterval(this.timer);
      this.timer = null;
    }
    this.messages.set([]);
  }

  refresh(): void {
    this.api.otpMessages().subscribe({
      next: (list) => this.messages.set(list),
      // Silencieux : pas de profil porteur, réseau coupé... la liste reste simplement vide ou inchangée.
      error: () => undefined,
    });
  }

  ngOnDestroy(): void {
    this.stop();
  }
}
