import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { Router, provideRouter } from '@angular/router';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { isSatisfied } from '../../core/auth/access';
import { AccountingExport, AccountingExportPreview, BankTransaction, LinkableInstallment, PeriodReport, SupplierReport } from '../../shared/models';
import { SupplierService } from '../suppliers/supplier.service';
import { AccountingExportComponent } from './accounting-export.component';
import { BankStatementComponent } from './bank-statement.component';
import { BankStatementService } from './bank-statement.service';
import { BookkeepingService } from './bookkeeping.service';
import { LinkInstallmentsDialogComponent } from './link-installments-dialog.component';
import { PurchaseReportComponent } from './purchase-report.component';

/* Schermen van fase 3: bankafschrift koppelen, termijnen aanvinken, rapportage en export. */
describe('Afletteren, rapportage en export (schermen)', () => {
  let authorities: string[];
  const auth = () => ({
    provide: AuthService,
    useValue: {
      hasAuthority: (a: string) => authorities.includes(a),
      can: (access: Parameters<typeof isSatisfied>[0]) => isSatisfied(access, authorities),
      currentUser: () => ({}),
    },
  });

  const tx = (overrides: Partial<BankTransaction> = {}): BankTransaction => ({
    bankTransactionId: 't-1', bookingDate: '2026-08-01', amount: -1000, accountIban: 'NL91ABNA0417164300',
    counterpartyIban: 'HR1210010051863000160', counterpartyName: 'Villa Maslina', description: 'ref VM-118',
    endToEndId: null, fileName: 'afschrift.xml', matchType: null, ignored: false, matchedAt: null, matchedBy: null,
    supplierPaymentId: null, paymentBatchId: null, supplierId: 's-1', supplierName: 'Villa Maslina',
    suggestions: [{
      kind: 'payment', supplierId: 's-1', supplierName: 'Villa Maslina', amount: 1000, supplierPaymentId: 'p-1',
      paymentBatchId: 'pb-1', executionDate: '2026-07-30', purchaseInvoiceId: null, invoiceNumber: null, installmentIds: [],
    }],
    ...overrides,
  });

  beforeEach(() => (authorities = ['SUPPLIER_PAYMENT_READ', 'SUPPLIER_PAYMENT_CREATE', 'PURCHASE_READ',
    'ACCOUNTING_EXPORT_READ', 'ACCOUNTING_EXPORT_CREATE']));

  describe('BankStatementComponent', () => {
    let service: jasmine.SpyObj<BankStatementService>;

    function setup(open: BankTransaction[], handled: BankTransaction[] = []) {
      service = jasmine.createSpyObj('BankStatementService', ['getOpen', 'getHandled', 'upload', 'link', 'unlink', 'ignore']);
      service.getOpen.and.returnValue(of(open));
      service.getHandled.and.returnValue(of(handled));
      service.unlink.and.returnValue(of(tx()));
      service.link.and.returnValue(of(tx()));
      service.ignore.and.returnValue(of(tx({ ignored: true })));
      TestBed.configureTestingModule({
        imports: [BankStatementComponent, NoopAnimationsModule],
        providers: [provideRouter([]), { provide: BankStatementService, useValue: service }, auth()],
      });
      const fixture = TestBed.createComponent(BankStatementComponent);
      spyOn((fixture.componentInstance as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
      fixture.detectChanges();
      return { fixture, el: fixture.nativeElement as HTMLElement };
    }

    /** Opent het tabblad Gekoppeld (laadt de lijst pas dan). */
    function showHandled(fixture: ReturnType<typeof setup>['fixture']) {
      (fixture.nativeElement.querySelectorAll('[role="tab"]')[1] as HTMLElement).click();
      fixture.detectChanges();
      tick(500);
      fixture.detectChanges();
    }

    const handled = () => [
      tx({ bankTransactionId: 'h-1', matchType: 'automatic', supplierPaymentId: 'p-1', paymentBatchId: 'pb-1', suggestions: [] }),
      tx({ bankTransactionId: 'h-2', amount: -3.75, ignored: true, supplierId: null, supplierName: null, suggestions: [] }),
    ];

    it('gekoppeld: actiekolom met naar betaalrun en ontkoppelen, terugzetten bij een opzijgezette regel', fakeAsync(() => {
      const { fixture, el } = setup([], handled());
      const router = TestBed.inject(Router);
      spyOn(router, 'navigate').and.resolveTo(true);
      showHandled(fixture);

      const [linked, ignored] = Array.from(el.querySelectorAll<HTMLElement>('.handled-row'));
      expect(el.querySelector('.handled-table th.actions-header')?.textContent).toContain('Acties');
      expect(linked.querySelector('.unlink-btn')).not.toBeNull();
      expect(linked.querySelector('.unignore-btn')).toBeNull();
      expect(ignored.querySelector('.unlink-btn')).toBeNull();
      expect(ignored.querySelector('.to-run-btn')).toBeNull();

      (linked.querySelector('.to-run-btn') as HTMLButtonElement).click();
      expect(router.navigate).toHaveBeenCalledWith(['/payment-batches', 'pb-1'], { queryParams: { readonly: 'true' } });
      (linked.querySelector('.unlink-btn') as HTMLButtonElement).click();
      expect(service.unlink).toHaveBeenCalledWith('h-1');
      (ignored.querySelector('.unignore-btn') as HTMLButtonElement).click();
      expect(service.ignore).toHaveBeenCalledWith('h-2', false);
    }));

    it('gekoppeld zonder SUPPLIER_PAYMENT_CREATE: alleen naar de betaalrun', fakeAsync(() => {
      authorities = ['SUPPLIER_PAYMENT_READ'];
      const { fixture, el } = setup([], handled());
      showHandled(fixture);
      expect(el.querySelector('.to-run-btn')).not.toBeNull();
      expect(el.querySelector('.unlink-btn')).toBeNull();
      expect(el.querySelector('.unignore-btn')).toBeNull();
    }));

    it('toont de te koppelen afschrijving met voorstel en koppelt aan de overboeking', () => {
      const { el } = setup([tx()]);
      expect(el.querySelectorAll('.transaction-card').length).toBe(1);
      expect(el.querySelector('.supplier-badge')).not.toBeNull();
      (el.querySelector('.use-suggestion-btn') as HTMLButtonElement).click();
      expect(service.link).toHaveBeenCalledWith('t-1', { supplierPaymentId: 'p-1' });
    });

    it('zet een regel opzij', () => {
      const { el } = setup([tx({ suggestions: [] })]);
      (el.querySelector('.ignore-btn') as HTMLButtonElement).click();
      expect(service.ignore).toHaveBeenCalledWith('t-1', true);
    });

    it('zonder SUPPLIER_PAYMENT_CREATE: alleen kijken', () => {
      authorities = ['SUPPLIER_PAYMENT_READ'];
      const { el } = setup([tx()]);
      expect(el.querySelector('.transaction-card')).not.toBeNull();
      expect(el.querySelector('.upload-btn')).toBeNull();
      expect(el.querySelector('.use-suggestion-btn')).toBeNull();
      expect(el.querySelector('.ignore-btn')).toBeNull();
    });
  });

  describe('LinkInstallmentsDialogComponent', () => {
    const inst = (id: string, payable: number): LinkableInstallment => ({
      bookingCostInstallmentId: id, bookingCostId: 'c-' + id, bookingId: 'b-1', bookingNumber: '2027-041',
      description: 'Verblijf', supplierReference: null, kind: 'deposit', dueDate: '2026-08-01', amount: payable, payable, released: true,
    });
    let service: jasmine.SpyObj<BankStatementService>;
    let close: jasmine.Spy;

    function setup(amount: number, list = [inst('i-1', 600), inst('i-2', 400.10), inst('i-3', 250)]) {
      service = jasmine.createSpyObj('BankStatementService', ['linkable', 'link']);
      service.linkable.and.returnValue(of(list));
      service.link.and.returnValue(of(tx()));
      close = jasmine.createSpy('close');
      TestBed.configureTestingModule({
        imports: [LinkInstallmentsDialogComponent, NoopAnimationsModule],
        providers: [
          { provide: MAT_DIALOG_DATA, useValue: { transaction: tx({ amount }) } },
          { provide: MatDialogRef, useValue: { close } },
          { provide: BankStatementService, useValue: service },
          { provide: SupplierService, useValue: { getAll: () => of([{ supplierId: 's-1', name: 'Villa Maslina' }]) } },
        ],
      });
      const fixture = TestBed.createComponent(LinkInstallmentsDialogComponent);
      fixture.detectChanges();
      return fixture.componentInstance;
    }

    it('laadt de termijnen van de herkende leverancier en koppelt pas als het bedrag precies opgaat', () => {
      const c = setup(-1000.10);
      expect(service.linkable).toHaveBeenCalledWith('t-1', 's-1');
      c.toggle(c.installments()[0]);
      expect(c.canLink()).toBeFalse();
      c.toggle(c.installments()[1]);
      expect(c.remaining()).toBe(0);
      expect(c.canLink()).toBeTrue();
      c.link();
      expect(service.link).toHaveBeenCalledWith('t-1', { installmentIds: ['i-1', 'i-2'] });
      expect(close).toHaveBeenCalledWith(true);
    });

    it('het laatst aangevinkte termijn mag deels, een overbodig termijn niet', () => {
      const c = setup(-700);
      c.toggle(c.installments()[0]);
      c.toggle(c.installments()[1]);
      expect(c.canLink()).toBeTrue();
      c.toggle(c.installments()[2]);
      expect(c.canLink()).toBeFalse();
    });

    it('een bijschrijving van de leverancier koppelt aan tegoeden', () => {
      const c = setup(80, [inst('i-1', -50), inst('i-2', -40)]);
      expect(c.credit).toBeTrue();
      c.toggle(c.installments()[0]);
      expect(c.remaining()).toBe(3000);
      expect(c.canLink()).toBeFalse();
      c.toggle(c.installments()[1]);
      expect(c.chosenTotal()).toBe(-90);
      expect(c.canLink()).toBeTrue();
    });
  });

  describe('PurchaseReportComponent', () => {
    const period: PeriodReport = {
      from: '2026-07-01', until: '2026-07-31',
      total: { bookingCount: 1, sold: 1685, received: 500, purchased: 1000, paid: 1000, margin: 685, marginPercentage: 40.7 },
      trips: [{ bookingId: 'b-1', bookingNumber: 'BK-2026-004', bookerName: 'Thomas Smit', departure: '2026-07-20',
        returnDate: '2026-07-27', sold: 1685, received: 500, purchased: 1000, paid: 1000, margin: 685, marginPercentage: 40.7 }],
    };
    const row = { supplierId: 's-1', supplierName: 'Villa Maslina', costCount: 1, agreed: 1000, invoiced: 1000, paid: 1000,
      open: 0, overdue: 0, invoiceAdjustments: 0, invoiceAdjustmentAmount: 0 };
    const suppliers: SupplierReport = { from: '2026-07-01', until: '2026-07-31', rows: [row], total: { ...row, supplierId: null, supplierName: null } };
    let service: jasmine.SpyObj<BookkeepingService>;

    function setup() {
      service = jasmine.createSpyObj('BookkeepingService', ['byPeriod', 'bySupplier']);
      service.byPeriod.and.returnValue(of(period));
      service.bySupplier.and.returnValue(of(suppliers));
      TestBed.configureTestingModule({
        imports: [PurchaseReportComponent, NoopAnimationsModule],
        providers: [provideRouter([]), { provide: BookkeepingService, useValue: service }, auth()],
      });
      const fixture = TestBed.createComponent(PurchaseReportComponent);
      fixture.detectChanges();
      return { c: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
    }

    it('toont de reizen van de periode en de tabbladen', () => {
      const { c, el } = setup();
      expect(el.querySelectorAll('.trip-row').length).toBe(1);
      expect(el.querySelector('.trip-count')?.textContent?.trim()).toBe('1');
      expect(el.querySelectorAll('.mdc-tab').length).toBe(2);
      expect(c.suppliers()).toEqual(suppliers);
    });

    it('zonder SUPPLIER_PAYMENT_READ geen overzicht per leverancier', () => {
      authorities = ['PURCHASE_READ'];
      const { el } = setup();
      expect(service.bySupplier).not.toHaveBeenCalled();
      expect(el.querySelectorAll('.mdc-tab').length).toBe(1);
    });
  });

  describe('AccountingExportComponent', () => {
    const preview = (itemCount: number): AccountingExportPreview => ({
      periodFrom: '2026-11-01', periodUntil: '2026-11-30', suggestedFrom: '2026-11-01', suggestedUntil: '2026-11-30',
      parts: [
        { type: 'purchase_invoice', newCount: itemCount, correctionCount: 0 },
        { type: 'supplier_payment', newCount: 0, correctionCount: 0 },
        { type: 'booking', newCount: 0, correctionCount: 0 },
        { type: 'booker_payment', newCount: 0, correctionCount: 0 },
        { type: 'price_change', newCount: 0, correctionCount: 0 },
      ],
      itemCount, correctionCount: 0,
    });
    let service: jasmine.SpyObj<BookkeepingService>;

    const earlier: AccountingExport = {
      accountingExportId: 'e-1', periodFrom: '2026-10-01', periodUntil: '2026-10-31', format: 'csv_zip',
      fileName: 'export.zip', itemCount: 4, correctionCount: 0, createdAt: '2026-11-02T09:00:00', createdBy: null,
      createdByName: 'Kees',
    };

    function setup(items: number, exports: AccountingExport[] = []) {
      service = jasmine.createSpyObj('BookkeepingService', ['getExports', 'preview', 'createExport', 'download']);
      service.getExports.and.returnValue(of(exports));
      service.preview.and.returnValue(of(preview(items)));
      TestBed.configureTestingModule({
        imports: [AccountingExportComponent, NoopAnimationsModule],
        providers: [{ provide: BookkeepingService, useValue: service }, auth()],
      });
      const fixture = TestBed.createComponent(AccountingExportComponent);
      fixture.detectChanges();
      return { fixture, c: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
    }

    it('neemt de voorgestelde periode over en toont de aantallen per onderdeel', () => {
      const { c, el } = setup(2);
      expect(service.preview).toHaveBeenCalledWith();
      expect(c.form.getRawValue()).toEqual({ from: '2026-11-01', until: '2026-11-30' });
      expect(el.querySelectorAll('.part-row').length).toBe(5);
      expect((el.querySelector('.create-btn') as HTMLButtonElement).disabled).toBeFalse();
    });

    it('niets nieuws: maken kan niet', () => {
      const { el } = setup(0);
      expect(el.querySelector('.nothing-new')).not.toBeNull();
      expect((el.querySelector('.create-btn') as HTMLButtonElement).disabled).toBeTrue();
    });

    it('een andere periode eerst opnieuw controleren', fakeAsync(() => {
      const { fixture, c, el } = setup(2);
      c.form.controls.until.setValue('2026-12-31');
      tick();
      fixture.detectChanges();
      expect((el.querySelector('.create-btn') as HTMLButtonElement).disabled).toBeTrue();
    }));

    it('eerdere export: downloaden in de actiekolom', () => {
      const { el } = setup(0, [earlier]);
      expect(el.querySelector('.export-table th.actions-header')?.textContent).toContain('Acties');
      expect(el.querySelector('.export-row .actions-cell .download-btn')).not.toBeNull();
    });

    it('zonder ACCOUNTING_EXPORT_CREATE alleen de lijst', () => {
      authorities = ['ACCOUNTING_EXPORT_READ'];
      const { el } = setup(2);
      expect(service.preview).not.toHaveBeenCalled();
      expect(el.querySelector('.new-export-card')).toBeNull();
      expect(el.querySelector('.no-exports')).not.toBeNull();
    });
  });
});
