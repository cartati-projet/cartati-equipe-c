import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import {
  Account,
  Card,
  CardCreated,
  CreateVirtualCardRequest,
  Holder,
  LedgerEntry,
  OtpMessage,
  Page,
  UpdateLimitsRequest,
  WalletEnrollment,
} from './models';

const BASE = '/api/issuer';

/** Tous les appels vers issuer-service, via la gateway. Le jeton est ajouté par l'intercepteur. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  me() {
    return this.http.get<Holder>(`${BASE}/holders/me`);
  }

  accounts() {
    return this.http.get<Account[]>(`${BASE}/accounts`);
  }

  ledger(accountId: string, page = 0, size = 20) {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<Page<LedgerEntry>>(`${BASE}/accounts/${accountId}/ledger`, { params });
  }

  cards() {
    return this.http.get<Card[]>(`${BASE}/cards`);
  }

  card(id: string) {
    return this.http.get<Card>(`${BASE}/cards/${id}`);
  }

  activate(id: string) {
    return this.http.post<Card>(`${BASE}/cards/${id}/activate`, {});
  }

  /** Opposition : bloque la carte. Seule la banque peut la débloquer. */
  block(id: string) {
    return this.http.post<Card>(`${BASE}/cards/${id}/block`, {});
  }

  updateLimits(id: string, limits: UpdateLimitsRequest) {
    return this.http.put<Card>(`${BASE}/cards/${id}/limits`, limits);
  }

  topUp(id: string, amountCents: number) {
    return this.http.post<Account>(`${BASE}/cards/${id}/topup`, { amountCents });
  }

  addToWallet(id: string) {
    return this.http.post<WalletEnrollment>(`${BASE}/cards/${id}/wallet`, {});
  }

  removeFromWallet(id: string) {
    return this.http.delete<Card>(`${BASE}/cards/${id}/wallet`);
  }

  createVirtualCard(request: CreateVirtualCardRequest) {
    return this.http.post<CardCreated>(`${BASE}/cards`, request);
  }

  otpMessages() {
    return this.http.get<OtpMessage[]>(`${BASE}/me/otp-messages`);
  }
}
