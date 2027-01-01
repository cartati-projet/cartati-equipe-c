import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Card } from '../core/models';
import { HolderDetailPage } from './holder-detail';
import { NewClientPage } from './new-client';
import { SwitchPage } from './switch';

function setup() {
  sessionStorage.clear();
  TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
  return TestBed.inject(HttpTestingController);
}

const limits = { perTxCents: 100000, dailyCents: 200000, monthlyCents: 500000, perTxCeilingCents: 500000, dailyCeilingCents: 1000000, monthlyCeilingCents: 5000000 };
const card = (over: Partial<Card> = {}): Card => ({
  id: 'c1', type: 'CLASSIC', status: 'ACTIVE', maskedNumber: '400000******0002', expiryMonth: 12, expiryYear: 2029,
  validUntil: null, holderId: 'h1', accountId: 'a1', parentCardId: null, singleUse: false, maxAmountCents: null,
  limits, walletActive: false, ...over,
});
const account = { id: 'a1', holderId: 'h1', kind: 'MAIN', currency: 'MAD', balanceCents: 100000, reservedCents: 0, availableCents: 100000 };

async function openDetail(ctrl: HttpTestingController, cards: Card[]) {
  const fixture = TestBed.createComponent(HolderDetailPage);
  fixture.componentRef.setInput('id', 'h1');
  fixture.detectChanges();
  await fixture.whenStable();
  ctrl.expectOne('/api/issuer/holders/h1').flush({ id: 'h1', userId: 'u1', fullName: 'Test Client' });
  ctrl.expectOne('/api/users/u1').flush({
    id: 'u1', phoneNumber: '0611111111', firstName: 'Test', lastName: 'Client', email: 'client@test.ma', role: 'CLIENT',
    status: 'ACTIVE', mustChangePassword: true, createdAt: '2026-12-26T10:00:00Z',
  });
  ctrl.expectOne((r) => r.url === '/api/issuer/accounts').flush([account]);
  ctrl.expectOne((r) => r.url === '/api/issuer/cards').flush(cards);
  await fixture.whenStable();
  fixture.detectChanges();
  return fixture;
}

describe('NewClientPage', () => {
  const fill = (page: NewClientPage) =>
    page.form.setValue({
      firstName: 'Test', lastName: 'Client', phoneNumber: '0611111111', email: 'c@test.ma', nationalId: 'AB123456', deposit: '100,50', withCard: true,
    });

  it('creates user, holder, account, card and activates it, with amounts in integer cents', async () => {
    const ctrl = setup();
    const fixture = TestBed.createComponent(NewClientPage);
    const page = fixture.componentInstance;
    fill(page);
    page.submit();

    ctrl.expectOne('/api/users').flush({ user: { id: 'u1', phoneNumber: '0611111111' }, temporaryPassword: 'Temp1234567' });
    await fixture.whenStable();
    const holderReq = ctrl.expectOne('/api/issuer/holders');
    expect(holderReq.request.body).toEqual({ userId: 'u1', fullName: 'Test Client' });
    holderReq.flush({ id: 'h1', userId: 'u1', fullName: 'Test Client' });
    await fixture.whenStable();
    const accountReq = ctrl.expectOne('/api/issuer/accounts');
    expect(accountReq.request.body).toEqual({ holderId: 'h1', currency: 'MAD', initialDepositCents: 10050 });
    accountReq.flush({ ...account });
    await fixture.whenStable();
    ctrl.expectOne('/api/issuer/cards').flush({ card: card({ status: 'INACTIVE' }), number: '4000000000000002', cvv: '123' });
    await fixture.whenStable();
    ctrl.expectOne('/api/issuer/cards/c1/activate').flush(card());
    await fixture.whenStable();

    expect(page.done()).toBe(true);
    expect(page.error()).toBeNull();
    expect(page.card()?.cvv).toBe('123');
  });

  it('resumes after a failure without creating the user twice', async () => {
    const ctrl = setup();
    const fixture = TestBed.createComponent(NewClientPage);
    const page = fixture.componentInstance;
    fill(page);
    page.submit();

    ctrl.expectOne('/api/users').flush({ user: { id: 'u1', phoneNumber: '0611111111' }, temporaryPassword: 'Temp1234567' });
    await fixture.whenStable();
    ctrl.expectOne('/api/issuer/holders').flush({ code: 'SERVICE_UNAVAILABLE' }, { status: 503, statusText: 'x' });
    await fixture.whenStable();
    expect(page.failedStep()).toBe('holder');
    expect(page.done()).toBe(false);

    page.submit();
    ctrl.expectNone('/api/users');
    ctrl.expectOne('/api/issuer/holders').flush({ id: 'h1', userId: 'u1', fullName: 'Test Client' });
    await fixture.whenStable();
    expect(page.holder()?.id).toBe('h1');
  });

  it('refuses invalid phone numbers and amounts before calling the server', () => {
    const ctrl = setup();
    const page = TestBed.createComponent(NewClientPage).componentInstance;
    fill(page);
    page.form.patchValue({ phoneNumber: '0411111111' });
    expect(page.form.invalid).toBe(true);
    page.form.patchValue({ phoneNumber: '0611111111', deposit: '12,345' });
    expect(page.form.invalid).toBe(true);
    page.submit();
    ctrl.expectNone('/api/users');
  });
});

describe('HolderDetailPage', () => {
  it('shows the client details read from the user service', async () => {
    const ctrl = setup();
    const fixture = await openDetail(ctrl, []);
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('0611111111');
    expect(text).toContain('client@test.ma');
    expect(text).toContain('Mot de passe provisoire');
    expect(text).not.toContain('AB123456');
  });

  it('shows the unblock action for a blocked card and calls the staff endpoint', async () => {
    const ctrl = setup();
    const fixture = await openDetail(ctrl, [card({ status: 'BLOCKED' })]);
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Débloquer');
    expect(text).not.toContain('Bloquer la carte');

    fixture.componentInstance.run('Carte débloquée.', fixture.componentInstance.api.unblockCard('c1'));
    ctrl.expectOne('/api/issuer/cards/c1/unblock').flush(card());
    // la fiche est rechargée après l'action
    ctrl.expectOne('/api/issuer/holders/h1').flush({ id: 'h1', userId: 'u1', fullName: 'Test Client' });
    ctrl.expectOne('/api/users/u1').flush({ id: 'u1', phoneNumber: '0611111111', firstName: 'Test', lastName: 'Client', email: null, role: 'CLIENT', status: 'ACTIVE', mustChangePassword: false, createdAt: '2026-12-26T10:00:00Z' });
    ctrl.expectOne((r) => r.url === '/api/issuer/accounts').flush([account]);
    ctrl.expectOne((r) => r.url === '/api/issuer/cards').flush([card()]);
    await fixture.whenStable();
    expect(fixture.componentInstance.notice()).toBe('Carte débloquée.');
  });

  it('validates limits before calling the server', async () => {
    const ctrl = setup();
    const fixture = await openDetail(ctrl, [card()]);
    const page = fixture.componentInstance;
    page.openPanel('limits', card());
    page.limitsForm.patchValue({ perTx: '3000', daily: '2000', monthly: '5000' });
    page.saveLimits('c1');
    ctrl.expectNone('/api/issuer/cards/c1/limits');
    expect(page.error()).toContain('par opération');

    page.limitsForm.patchValue({ perTx: '1000', daily: '2000', monthly: '5000' });
    page.saveLimits('c1');
    const req = ctrl.expectOne('/api/issuer/cards/c1/limits');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toMatchObject({ perTxCents: 100000, dailyCents: 200000, monthlyCents: 500000 });
  });

  it('creates a prepaid card with the holder and the top-up in cents', async () => {
    const ctrl = setup();
    const fixture = await openDetail(ctrl, []);
    const page = fixture.componentInstance;
    page.newCardForm.setValue({ type: 'PREPAID', topUp: '500' });
    page.issue();
    const req = ctrl.expectOne('/api/issuer/cards');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ type: 'PREPAID', holderId: 'h1', initialTopUpCents: 50000 });
  });

  it('refuses a deposit of zero', async () => {
    const ctrl = setup();
    const fixture = await openDetail(ctrl, []);
    const page = fixture.componentInstance;
    page.depositForm.setValue({ amount: '0' });
    page.deposit('a1');
    ctrl.expectNone('/api/issuer/accounts/a1/deposit');
    expect(page.error()).toContain('supérieur à zéro');
  });
});

describe('SwitchPage', () => {
  it('only accepts a real transaction identifier', () => {
    const ctrl = setup();
    const page = TestBed.createComponent(SwitchPage).componentInstance;
    page.journalForm.setValue({ tx: 'pas-un-uuid' });
    page.search();
    ctrl.expectNone((r) => r.url.startsWith('/api/switch/admin/journal'));
    page.journalForm.setValue({ tx: '123e4567-e89b-12d3-a456-426614174000' });
    page.search();
    ctrl.expectOne('/api/switch/admin/journal/123e4567-e89b-12d3-a456-426614174000').flush([]);
  });
});
