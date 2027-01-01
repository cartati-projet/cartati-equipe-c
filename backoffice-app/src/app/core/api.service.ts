import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import {
  Account,
  Card,
  CardCreated,
  ClearingBatch,
  CreateCardRequest,
  CreateUserRequest,
  CreatedUser,
  Discrepancy,
  DiscrepancyKind,
  DiscrepancyStatus,
  FaultMode,
  FaultSetting,
  Holder,
  Integrity,
  JournalEntry,
  LedgerEntry,
  Page,
  ReconBatch,
  ReconRun,
  SpringPage,
  UpdateLimitsRequest,
  User,
} from './models';

/** Tous les appels du back-office, via la passerelle. Le jeton est ajouté par l'intercepteur. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  // ---------------------------------------------------------------- utilisateurs (socle)
  users(page = 0, size = 20) {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<SpringPage<User>>('/api/users', { params });
  }

  user(id: string) {
    return this.http.get<User>(`/api/users/${id}`);
  }

  createUser(request: CreateUserRequest) {
    return this.http.post<CreatedUser>('/api/users', request);
  }

  blockUser(id: string) {
    return this.http.patch<User>(`/api/users/${id}/block`, {});
  }

  // ---------------------------------------------------------------- banque émettrice
  holders(userId?: string) {
    let params = new HttpParams();
    if (userId) {
      params = params.set('userId', userId);
    }
    return this.http.get<Holder[]>('/api/issuer/holders', { params });
  }

  holder(id: string) {
    return this.http.get<Holder>(`/api/issuer/holders/${id}`);
  }

  createHolder(userId: string, fullName: string) {
    return this.http.post<Holder>('/api/issuer/holders', { userId, fullName });
  }

  accounts(holderId: string) {
    return this.http.get<Account[]>('/api/issuer/accounts', { params: new HttpParams().set('holderId', holderId) });
  }

  createAccount(holderId: string, currency: string, initialDepositCents: number) {
    return this.http.post<Account>('/api/issuer/accounts', { holderId, currency, initialDepositCents });
  }

  deposit(accountId: string, amountCents: number) {
    return this.http.post<Account>(`/api/issuer/accounts/${accountId}/deposit`, { amountCents });
  }

  integrity(accountId: string) {
    return this.http.get<Integrity>(`/api/issuer/accounts/${accountId}/integrity`);
  }

  ledger(accountId: string, page = 0, size = 10) {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<Page<LedgerEntry>>(`/api/issuer/accounts/${accountId}/ledger`, { params });
  }

  cards(holderId: string) {
    return this.http.get<Card[]>('/api/issuer/cards', { params: new HttpParams().set('holderId', holderId) });
  }

  createCard(request: CreateCardRequest) {
    return this.http.post<CardCreated>('/api/issuer/cards', request);
  }

  activateCard(id: string) {
    return this.http.post<Card>(`/api/issuer/cards/${id}/activate`, {});
  }

  blockCard(id: string) {
    return this.http.post<Card>(`/api/issuer/cards/${id}/block`, {});
  }

  unblockCard(id: string) {
    return this.http.post<Card>(`/api/issuer/cards/${id}/unblock`, {});
  }

  updateLimits(id: string, request: UpdateLimitsRequest) {
    return this.http.put<Card>(`/api/issuer/cards/${id}/limits`, request);
  }

  topUp(cardId: string, amountCents: number) {
    return this.http.post<Account>(`/api/issuer/cards/${cardId}/topup`, { amountCents });
  }

  // ---------------------------------------------------------------- switch (équipe B)
  journal(transactionId: string) {
    return this.http.get<JournalEntry[]>(`/api/switch/admin/journal/${transactionId}`);
  }

  faultMode() {
    return this.http.get<FaultSetting>('/api/switch/admin/fault-mode');
  }

  setFaultMode(mode: FaultMode, delayMs: number) {
    return this.http.put<FaultSetting>('/api/switch/admin/fault-mode', { mode, delayMs });
  }

  // ---------------------------------------------------------------- compensation (équipe B)
  clearingBatches() {
    return this.http.get<ClearingBatch[]>('/api/clearing/batches');
  }

  generateClearing(date: string) {
    return this.http.post<ClearingBatch>('/api/clearing/batches', { date });
  }

  clearingFile(batchId: string) {
    return this.http.get(`/api/clearing/batches/${batchId}/file`, { responseType: 'text' });
  }

  // ---------------------------------------------------------------- réconciliation (équipe C)
  reconBatches(page = 0, size = 20) {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<Page<ReconBatch>>('/api/reconciliation/batches', { params });
  }

  reconRuns(batchId: string) {
    return this.http.get<ReconRun[]>(`/api/reconciliation/batches/${batchId}/runs`);
  }

  reconcile(batchId: string) {
    return this.http.post<ReconBatch>(`/api/reconciliation/batches/${batchId}/reconcile`, {});
  }

  discrepancies(filter: { batchId?: string; status?: DiscrepancyStatus; kind?: DiscrepancyKind }, page = 0, size = 50) {
    let params = new HttpParams().set('page', page).set('size', size);
    if (filter.batchId) {
      params = params.set('batchId', filter.batchId);
    }
    if (filter.status) {
      params = params.set('status', filter.status);
    }
    if (filter.kind) {
      params = params.set('kind', filter.kind);
    }
    return this.http.get<Page<Discrepancy>>('/api/reconciliation/discrepancies', { params });
  }

  resolveDiscrepancy(id: string, note: string) {
    return this.http.post<Discrepancy>(`/api/reconciliation/discrepancies/${id}/resolve`, { note });
  }
}
