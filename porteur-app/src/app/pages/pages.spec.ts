import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Card, CardCreated } from '../core/models';
import { CardDetailPage } from './card-detail';
import { passwordStrength, sameAs } from './change-password';
import { NewVirtualCardPage } from './new-virtual-card';
import { FormControl, FormGroup } from '@angular/forms';

const card = (over: Partial<Card> = {}): Card => ({
  id: 'c1', type: 'CLASSIC', status: 'ACTIVE', maskedNumber: '400000******0002', expiryMonth: 12, expiryYear: 2029,
  validUntil: null, holderId: 'h1', accountId: 'a1', parentCardId: null, singleUse: false, maxAmountCents: null,
  limits: { perTxCents: 100000, dailyCents: 200000, monthlyCents: 500000, perTxCeilingCents: 500000, dailyCeilingCents: 1000000, monthlyCeilingCents: 5000000 },
  walletActive: false, ...over,
});

const account = { id: 'a1', holderId: 'h1', kind: 'MAIN', currency: 'MAD', balanceCents: 100000, reservedCents: 0, availableCents: 100000 };

function setup() {
  TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()] });
  return TestBed.inject(HttpTestingController);
}

describe('password rules (same as the server)', () => {
  it('requires lower, upper and a digit', () => {
    expect(passwordStrength(new FormControl('abcdefghij'))).not.toBeNull();
    expect(passwordStrength(new FormControl('Abcdefghij'))).not.toBeNull();
    expect(passwordStrength(new FormControl('Abcdefghi1'))).toBeNull();
  });

  it('confirmation must match', () => {
    const group = new FormGroup({ a: new FormControl('x'), b: new FormControl('y', [sameAs('a')]) });
    expect(group.controls.b.hasError('mismatch')).toBe(true);
    group.controls.b.setValue('x');
    expect(group.controls.b.hasError('mismatch')).toBe(false);
  });
});

describe('CardDetailPage', () => {
  async function create(ctrl: HttpTestingController, c: Card) {
    const fixture = TestBed.createComponent(CardDetailPage);
    fixture.componentRef.setInput('id', 'c1');
    fixture.detectChanges();
    await fixture.whenStable();
    ctrl.expectOne('/api/issuer/cards/c1').flush(c);
    await fixture.whenStable();
    ctrl.expectOne('/api/issuer/accounts').flush([account]);
    await fixture.whenStable();
    ctrl.expectOne((r) => r.url === '/api/issuer/accounts/a1/ledger').flush({ items: [], page: 0, size: 8, totalItems: 0 });
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  it('validates limits before calling the server', async () => {
    const ctrl = setup();
    const fixture = await create(ctrl, card());
    const page = fixture.componentInstance;

    page.limitsForm.setValue({ perTx: '3000', daily: '2000', monthly: '5000' });
    expect(page.limitsProblem()).toContain('par opération');

    page.limitsForm.setValue({ perTx: '1000', daily: '2000', monthly: '60000' });
    expect(page.limitsProblem()).toContain('maximum');

    page.limitsForm.setValue({ perTx: '1000', daily: '2000', monthly: '5000' });
    expect(page.limitsProblem()).toBeNull();

    page.limitsForm.setValue({ perTx: '10.555', daily: '2000', monthly: '5000' });
    expect(page.limitsProblem()).toContain('valides');
  });

  it('sends limits as integer cents', async () => {
    const ctrl = setup();
    const fixture = await create(ctrl, card());
    const page = fixture.componentInstance;
    page.limitsForm.setValue({ perTx: '1500,5', daily: '2000', monthly: '5000' });
    page.saveLimits();
    const req = ctrl.expectOne('/api/issuer/cards/c1/limits');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ perTxCents: 150050, dailyCents: 200000, monthlyCents: 500000 });
    req.flush(card());
    ctrl.verify();
  });

  it('shows the wallet token as a QR code once, and forgets it when hidden', async () => {
    const ctrl = setup();
    const fixture = await create(ctrl, card());
    const page = fixture.componentInstance;
    page.wallet(true);
    const req = ctrl.expectOne('/api/issuer/cards/c1/wallet');
    expect(req.request.method).toBe('POST');
    req.flush({ card: card({ walletActive: true }), walletToken: 'wt_' + 'a'.repeat(43) });
    await fixture.whenStable();
    fixture.detectChanges();

    expect(page.walletToken()).toBe('wt_' + 'a'.repeat(43));
    expect(page.qrImage()).toMatch(/^data:image\/gif;base64,/);
    expect((fixture.nativeElement as HTMLElement).querySelector('img.qr')).not.toBeNull();
    // Le numéro complet de la carte n'est nulle part dans la page.
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('4000001234567893');

    page.hideToken();
    fixture.detectChanges();
    expect(page.walletToken()).toBeNull();
    expect((fixture.nativeElement as HTMLElement).querySelector('img.qr')).toBeNull();
  });

  it('shows no block button for an already blocked card', async () => {
    const ctrl = setup();
    const fixture = await create(ctrl, card({ status: 'BLOCKED' }));
    const root = fixture.nativeElement as HTMLElement;
    const buttons = Array.from(root.querySelectorAll('main > div button, main > .grid button')).map((b) => b.textContent?.trim());
    expect(buttons).not.toContain('Faire opposition');
    expect(root.textContent).toContain('Seule votre agence');
  });
});

describe('NewVirtualCardPage', () => {
  it('clears the full number and CVV from memory once the user confirms', async () => {
    const ctrl = setup();
    const fixture = TestBed.createComponent(NewVirtualCardPage);
    const page = fixture.componentInstance;
    // jsdom ne gère pas <dialog>.showModal : on le simule.
    const dialog = (fixture.nativeElement as HTMLElement).querySelector('dialog') as HTMLDialogElement;
    dialog.showModal = () => undefined;
    dialog.close = () => undefined;

    fixture.detectChanges();
    ctrl.expectOne('/api/issuer/cards').flush([card(), card({ id: 'c2', type: 'VIRTUAL' }), card({ id: 'c3', status: 'BLOCKED' })]);
    await fixture.whenStable();
    expect(page.parents().map((c) => c.id)).toEqual(['c1']); // ni virtuelle, ni bloquée

    page.form.patchValue({ maxAmount: '500', hours: '24', singleUse: true });
    page.submit();
    const req = ctrl.expectOne('/api/issuer/cards');
    expect(req.request.body.maxAmountCents).toBe(50000);
    expect(req.request.body.singleUse).toBe(true);
    expect(req.request.body.parentCardId).toBe('c1');
    const hoursAhead = (new Date(req.request.body.validUntil).getTime() - Date.now()) / 3_600_000;
    expect(hoursAhead).toBeGreaterThan(23.9);
    expect(hoursAhead).toBeLessThan(24.1);

    const created: CardCreated = { card: card({ id: 'v1', type: 'VIRTUAL' }), number: '4000001234567893', cvv: '123' };
    req.flush(created);
    expect(page.created()?.cvv).toBe('123');

    page.done(created.card);
    expect(page.created()).toBeNull();
  });

  it('refuses an invalid amount', () => {
    const ctrl = setup();
    const fixture = TestBed.createComponent(NewVirtualCardPage);
    fixture.detectChanges();
    ctrl.expectOne('/api/issuer/cards').flush([card()]);
    fixture.componentInstance.form.patchValue({ maxAmount: '12,345' });
    expect(fixture.componentInstance.maxCents()).toBeNull();
  });
});
