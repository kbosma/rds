import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of } from 'rxjs';
import { PaymentBatchDetailComponent } from './payment-batch-detail.component';
import { PaymentBatchService } from './payment-batch.service';
import { AuthService } from '../../core/auth/auth.service';
import { ConfirmService } from '../../shared/services/confirm.service';
import { PaymentBatch } from '../../shared/models';

/* Eén betaalrun: per status de juiste knoppen, waarschuwingen en de overgeslagen leveranciers. */
describe('PaymentBatchDetailComponent', () => {
  const batch = (overrides: Partial<PaymentBatch> = {}): PaymentBatch => ({
    paymentBatchId: 'pb-1', payUntilDate: '2026-12-10', executionDate: '2026-12-07', organizationBankAccountId: 'a-1',
    bankAccountIban: 'NL91ABNA0417164300', bankAccountHolder: 'Puurkroatie', status: 'draft', totalAmount: 2150,
    payments: [{
      supplierPaymentId: 'p-1', supplierId: 's-1', supplierName: 'Villa Maslina', iban: 'HR1210010051863000160',
      accountHolder: 'Villa Maslina d.o.o.', amount: 2150, status: 'prepared', paymentDate: null, endToEndId: 'RDS1',
      remittanceInfo: 'RDS betaalrun ref VM-118', ibanRecentlyChanged: true,
      items: [
        { bookingCostInstallmentId: 'i-1', bookingCostId: 'c-1', bookingId: 'b-1', bookingNumber: '2027-041',
          description: 'Verblijf', supplierReference: 'VM-118', kind: 'deposit', dueDate: '2026-12-05', amount: 1000, coverageRed: true },
        { bookingCostInstallmentId: 'i-2', bookingCostId: 'c-2', bookingId: 'b-2', bookingNumber: '2027-047',
          description: 'Verblijf', supplierReference: null, kind: 'balance', dueDate: '2026-12-08', amount: 1150, coverageRed: false },
      ],
    }],
    skipped: [{ supplierId: 's-2', supplierName: 'Bus Split', amount: 300, reason: 'no_iban' }],
    secondPersonNeeded: true, createdAt: '2026-12-04T09:00:00', createdBy: 'acc-1', approvedAt: null, approvedBy: null,
    fileCreatedAt: null, fileCreatedBy: null, ...overrides,
  });

  let service: jasmine.SpyObj<PaymentBatchService>;
  let authorities: string[];

  function setup(loaded: PaymentBatch, readonly = false) {
    service = jasmine.createSpyObj('PaymentBatchService',
      ['getById', 'approve', 'removeInstallment', 'removePayment', 'cancel', 'markPaid', 'markFailed', 'markAllPaid', 'pain001']);
    service.getById.and.returnValue(of(loaded));
    service.approve.and.returnValue(of(batch({ status: 'approved' })));
    service.markPaid.and.returnValue(of(batch({ status: 'completed' })));
    TestBed.configureTestingModule({
      imports: [PaymentBatchDetailComponent, NoopAnimationsModule],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: {
          paramMap: convertToParamMap({ id: 'pb-1' }),
          queryParamMap: convertToParamMap(readonly ? { readonly: 'true' } : {}) } } },
        { provide: PaymentBatchService, useValue: service },
        { provide: ConfirmService, useValue: { confirm: () => Promise.resolve(true) } },
        { provide: AuthService, useValue: { hasAuthority: (a: string) => authorities.includes(a), currentUser: () => ({}) } },
      ],
    });
    const fixture = TestBed.createComponent(PaymentBatchDetailComponent);
    spyOn((fixture.componentInstance as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
    fixture.detectChanges();
    return { fixture, c: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
  }

  beforeEach(() => (authorities = ['SUPPLIER_PAYMENT_READ', 'SUPPLIER_PAYMENT_CREATE', 'SUPPLIER_PAYMENT_APPROVE']));

  it('concept: overboeking met termijnen, waarschuwingen en overgeslagen leveranciers', () => {
    const { el } = setup(batch());

    expect(el.querySelectorAll('.payment-card').length).toBe(1);
    expect(el.querySelectorAll('.item-row').length).toBe(2);
    expect(el.querySelector('.iban-warning')).not.toBeNull();
    expect(el.querySelectorAll('.coverage-badge').length).toBe(1);
    expect(el.querySelector('.skipped-row')?.textContent).toContain('Geen IBAN bekend');
    expect(el.querySelector('.four-eyes-hint')).not.toBeNull();
    expect(el.querySelectorAll('.remove-item-btn').length).toBe(2);
    expect(el.querySelector('.download-btn')).toBeNull();
  });

  it('goedkeuren na bevestiging; daarna downloaden in plaats van wijzigen', fakeAsync(() => {
    const { c, el, fixture } = setup(batch());
    c.approve();
    tick();
    fixture.detectChanges();

    expect(service.approve).toHaveBeenCalledWith('pb-1');
    expect(el.querySelector('.download-btn')).not.toBeNull();
    expect(el.querySelector('.remove-payment-btn')).toBeNull();
    expect(el.querySelector('.approve-btn')).toBeNull();
  }));

  it('inzien vanuit de lijst: alleen lezen, ook met alle rechten', () => {
    const { el } = setup(batch(), true);
    for (const btn of ['.approve-btn', '.cancel-btn', '.remove-item-btn', '.remove-payment-btn', '.download-btn']) {
      expect(el.querySelector(btn)).withContext(btn).toBeNull();
    }
    expect(el.querySelectorAll('.payment-card').length).toBe(1);
  });

  it('zonder goedkeurrecht geen goedkeurknop', () => {
    authorities = ['SUPPLIER_PAYMENT_READ', 'SUPPLIER_PAYMENT_CREATE'];
    const { el } = setup(batch());
    expect(el.querySelector('.approve-btn')).toBeNull();
    expect(el.querySelector('.remove-payment-btn')).not.toBeNull();
  });

  it('bestand gemaakt: per overboeking betaald of mislukt', fakeAsync(() => {
    const sent = batch({ status: 'file_created' });
    sent.payments[0].status = 'sent';
    const { c, el } = setup(sent);

    expect(el.querySelector('.paid-btn')).not.toBeNull();
    expect(el.querySelector('.all-paid-btn')).not.toBeNull();
    c.markPaid(sent.payments[0]);
    tick();
    expect(service.markPaid).toHaveBeenCalledWith('pb-1', 'p-1', {});
  }));
});
