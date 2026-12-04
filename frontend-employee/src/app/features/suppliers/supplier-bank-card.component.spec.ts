import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of } from 'rxjs';
import { SupplierBankCardComponent } from './supplier-bank-card.component';
import { BankService } from '../purchase-invoices/bank.service';
import { AuthService } from '../../core/auth/auth.service';
import { SupplierBank, SupplierBankChange } from '../../shared/models';

/* IBAN van een leverancier (§11.3): telefonisch gecontroleerd, goedkeuren door een ander. */
describe('SupplierBankCardComponent', () => {
  const change: SupplierBankChange = {
    supplierBankChangeId: 'ch-1', supplierId: 's-1', supplierName: 'Villa', oldIban: null, newIban: 'HR1210010051863000160',
    oldBic: null, newBic: null, oldAccountHolder: null, newAccountHolder: 'Villa d.o.o.', phoneVerifiedBy: 'acc-1',
    phoneVerifiedAt: '2026-12-04T09:00:00', status: 'pending', approvedBy: null, approvedAt: null, effectiveFrom: null,
  };
  const bank = (overrides: Partial<SupplierBank> = {}): SupplierBank => ({
    supplierId: 's-1', iban: null, bic: null, accountHolderName: null, effectiveFrom: null, waiting: false, nonEuro: false,
    pendingChange: null, history: [], secondPersonNeeded: true, ...overrides,
  });

  let service: jasmine.SpyObj<BankService>;
  let authorities: string[];

  function setup(loaded: SupplierBank, me = 'acc-1') {
    service = jasmine.createSpyObj('BankService', ['getSupplierBank', 'requestChange', 'approveChange', 'rejectChange']);
    service.getSupplierBank.and.returnValue(of(loaded));
    service.requestChange.and.returnValue(of(bank({ pendingChange: change })));
    TestBed.configureTestingModule({
      imports: [SupplierBankCardComponent, NoopAnimationsModule],
      providers: [
        { provide: BankService, useValue: service },
        { provide: AuthService, useValue: { hasAuthority: (a: string) => authorities.includes(a), currentUser: () => ({ accountId: me }) } },
      ],
    });
    const fixture = TestBed.createComponent(SupplierBankCardComponent);
    fixture.componentRef.setInput('supplierId', 's-1');
    spyOn((fixture.componentInstance as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
    fixture.detectChanges();
    return { fixture, c: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
  }

  beforeEach(() => (authorities = ['SUPPLIER_READ', 'SUPPLIER_UPDATE', 'SUPPLIER_BANK_UPDATE']));

  it('IBAN vastleggen kan pas na het vinkje "telefonisch gecontroleerd"', fakeAsync(() => {
    const { c, el, fixture } = setup(bank());
    expect(el.querySelector('.no-iban')).not.toBeNull();
    c.startEdit();
    c.form.patchValue({ iban: 'HR12 1001 0051 8630 0016 0', accountHolderName: 'Villa d.o.o.' });
    fixture.detectChanges();
    expect((el.querySelector('.save-iban-btn') as HTMLButtonElement).disabled).toBeTrue();

    c.form.patchValue({ phoneVerified: true });
    fixture.detectChanges();
    (el.querySelector('.save-iban-btn') as HTMLButtonElement).click();
    tick();
    fixture.detectChanges();

    expect(service.requestChange).toHaveBeenCalledWith('s-1', jasmine.objectContaining({ phoneVerified: true, bic: null }));
    expect(el.querySelector('.pending-iban')?.textContent).toContain('HR1210010051863000160');
  }));

  it('een eigen wijziging keur je niet zelf goed', () => {
    const { el } = setup(bank({ pendingChange: change }));
    expect(el.querySelector('.own-change')).not.toBeNull();
    expect(el.querySelector('.approve-change-btn')).toBeNull();
    expect(el.querySelector('.reject-change-btn')).not.toBeNull();
  });

  it('een collega keurt de wijziging goed', fakeAsync(() => {
    const { el } = setup(bank({ pendingChange: change }), 'acc-2');
    service.approveChange.and.returnValue(of(bank({ iban: change.newIban, accountHolderName: 'Villa d.o.o.' })));
    (el.querySelector('.approve-change-btn') as HTMLButtonElement).click();
    tick();
    expect(service.approveChange).toHaveBeenCalledWith('ch-1');
  }));

  it('zonder SUPPLIER_BANK_UPDATE alleen inzien', () => {
    authorities = ['SUPPLIER_READ'];
    const { el } = setup(bank({ iban: 'NL91ABNA0417164300', accountHolderName: 'X', pendingChange: change }));
    expect(el.querySelector('.iban')?.textContent).toContain('NL91ABNA0417164300');
    expect(el.querySelector('.change-iban-btn')).toBeNull();
    expect(el.querySelector('.reject-change-btn')).toBeNull();
  });
});
