import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { Router, provideRouter } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ConfirmService } from '../../shared/services/confirm.service';
import { PaymentBatch, PaymentBatchListItem, PurchaseInvoiceListItem } from '../../shared/models';
import { PayViaRdsService } from '../organization-settings/pay-via-rds.service';
import { PaymentBatchListComponent } from '../payment-batches/payment-batch-list.component';
import { PaymentBatchService } from '../payment-batches/payment-batch.service';
import { BankService } from './bank.service';
import { PurchaseInvoiceListComponent } from './purchase-invoice-list.component';
import { PurchaseInvoiceService } from './purchase-invoice.service';

/* De actiekolom in de lijsten Inkoopfacturen en Betaalruns: welke iconen per status en authority. */
describe('Actiekolom inkooplijsten', () => {
  let authorities: string[];
  let router: Router;
  const auth = () => ({
    provide: AuthService,
    useValue: { hasAuthority: (a: string) => authorities.includes(a), currentUser: () => ({}) },
  });
  const confirm = () => ({
    provide: ConfirmService,
    useValue: { confirm: () => Promise.resolve(true), confirmDelete: () => Promise.resolve(true) },
  });
  const rows = (el: HTMLElement) => Array.from(el.querySelectorAll<HTMLElement>('tr.mat-mdc-row'));
  const has = (row: HTMLElement, selector: string) => row.querySelector(selector) !== null;

  function spyRouter() {
    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
  }

  describe('PurchaseInvoiceListComponent', () => {
    const invoice = (id: string, status: PurchaseInvoiceListItem['status']): PurchaseInvoiceListItem => ({
      purchaseInvoiceId: id, supplierId: 's-1', supplierName: 'Plavi Tours', invoiceNumber: 'F-' + id,
      invoiceDate: '2026-11-20', dueDate: null, totalAmount: 100, status, fileName: null, createdAt: '2026-11-20T10:00:00',
      createdBy: null,
    });
    let service: jasmine.SpyObj<PurchaseInvoiceService>;

    function setup() {
      service = jasmine.createSpyObj('PurchaseInvoiceService', ['getAll', 'delete']);
      service.getAll.and.returnValue(of([invoice('1', 'received'), invoice('2', 'approved')]));
      service.delete.and.returnValue(of(undefined));
      TestBed.configureTestingModule({
        imports: [PurchaseInvoiceListComponent, NoopAnimationsModule],
        providers: [provideRouter([]), { provide: PurchaseInvoiceService, useValue: service }, auth(), confirm()],
      });
      spyRouter();
      const fixture = TestBed.createComponent(PurchaseInvoiceListComponent);
      spyOn((fixture.componentInstance as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
      fixture.detectChanges();
      return { fixture, el: fixture.nativeElement as HTMLElement };
    }

    beforeEach(() => (authorities = ['PURCHASE_INVOICE_READ', 'PURCHASE_INVOICE_UPDATE']));

    it('inzien altijd; bewerken en verwijderen alleen tot goedkeuren', () => {
      const { el } = setup();
      const [open, approved] = rows(el);
      expect(has(open, '.action-view')).toBeTrue();
      expect(has(open, '.action-edit')).toBeTrue();
      expect(has(open, '.action-delete')).toBeTrue();
      expect(has(approved, '.action-view')).toBeTrue();
      expect(has(approved, '.action-edit')).toBeFalse();
      expect(has(approved, '.action-delete')).toBeFalse();
    });

    it('inzien opent de factuur alleen-lezen, bewerken gewoon', () => {
      const { el } = setup();
      (rows(el)[0].querySelector('.action-view') as HTMLButtonElement).click();
      expect(router.navigate).toHaveBeenCalledWith(['/purchase-invoices', '1'], { queryParams: { readonly: 'true' } });
      (rows(el)[0].querySelector('.action-edit') as HTMLButtonElement).click();
      expect(router.navigate).toHaveBeenCalledWith(['/purchase-invoices', '1']);
    });

    it('verwijderen na bevestiging haalt de regel weg', fakeAsync(() => {
      const { fixture, el } = setup();
      (rows(el)[0].querySelector('.action-delete') as HTMLButtonElement).click();
      tick();
      fixture.detectChanges();
      expect(service.delete).toHaveBeenCalledWith('1');
      expect(rows(el).length).toBe(1);
    }));

    it('zonder PURCHASE_INVOICE_UPDATE alleen inzien', () => {
      authorities = ['PURCHASE_INVOICE_READ'];
      const { el } = setup();
      expect(has(rows(el)[0], '.action-view')).toBeTrue();
      expect(has(rows(el)[0], '.action-edit')).toBeFalse();
      expect(has(rows(el)[0], '.action-delete')).toBeFalse();
    });
  });

  describe('PaymentBatchListComponent', () => {
    const batch = (id: string, status: PaymentBatchListItem['status']): PaymentBatchListItem => ({
      paymentBatchId: id, payUntilDate: '2026-11-30', executionDate: '2026-11-27', bankAccountIban: 'NL85INGB0006712345',
      status, paymentCount: 2, totalAmount: 2620.2, createdAt: '2026-11-26T10:00:00', createdBy: null, approvedAt: null,
      approvedBy: null,
    });
    let service: jasmine.SpyObj<PaymentBatchService>;

    function setup() {
      service = jasmine.createSpyObj('PaymentBatchService', ['getAll', 'cancel', 'create']);
      service.getAll.and.returnValue(of([batch('1', 'draft'), batch('2', 'approved'), batch('3', 'completed')]));
      service.cancel.and.returnValue(of({ status: 'cancelled' } as PaymentBatch));
      TestBed.configureTestingModule({
        imports: [PaymentBatchListComponent, NoopAnimationsModule],
        providers: [
          provideRouter([]),
          { provide: PaymentBatchService, useValue: service },
          { provide: BankService, useValue: { getAccounts: () => of([]) } },
          { provide: PayViaRdsService, useValue: { enabled: () => true } },
          auth(), confirm(),
        ],
      });
      spyRouter();
      const fixture = TestBed.createComponent(PaymentBatchListComponent);
      spyOn((fixture.componentInstance as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
      fixture.detectChanges();
      return { fixture, el: fixture.nativeElement as HTMLElement };
    }

    beforeEach(() => (authorities = ['SUPPLIER_PAYMENT_READ', 'SUPPLIER_PAYMENT_CREATE']));

    it('bewerken alleen bij een concept, annuleren tot het betaalbestand er is', () => {
      const { el } = setup();
      const [draft, approved, completed] = rows(el);
      expect(has(draft, '.action-edit')).toBeTrue();
      expect(has(draft, '.action-cancel')).toBeTrue();
      expect(has(approved, '.action-edit')).toBeFalse();
      expect(has(approved, '.action-cancel')).toBeTrue();
      expect(has(completed, '.action-view')).toBeTrue();
      expect(has(completed, '.action-edit')).toBeFalse();
      expect(has(completed, '.action-cancel')).toBeFalse();
      expect(has(draft, '.action-delete')).toBeFalse();
    });

    it('inzien opent de betaalrun alleen-lezen', () => {
      const { el } = setup();
      (rows(el)[2].querySelector('.action-view') as HTMLButtonElement).click();
      expect(router.navigate).toHaveBeenCalledWith(['/payment-batches', '3'], { queryParams: { readonly: 'true' } });
    });

    it('annuleren na bevestiging zet de status in de lijst', fakeAsync(() => {
      const { fixture, el } = setup();
      (rows(el)[0].querySelector('.action-cancel') as HTMLButtonElement).click();
      tick();
      fixture.detectChanges();
      expect(service.cancel).toHaveBeenCalledWith('1');
      expect(has(rows(el)[0], '.action-cancel')).toBeFalse();
      expect(rows(el)[0].textContent).toContain('Geannuleerd');
    }));

    it('zonder SUPPLIER_PAYMENT_CREATE alleen inzien', () => {
      authorities = ['SUPPLIER_PAYMENT_READ'];
      const { el } = setup();
      for (const row of rows(el)) {
        expect(has(row, '.action-view')).toBeTrue();
        expect(has(row, '.action-edit')).toBeFalse();
        expect(has(row, '.action-cancel')).toBeFalse();
      }
    });
  });
});
