import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of } from 'rxjs';
import { PurchaseInvoiceEditorComponent } from './purchase-invoice-editor.component';
import { PurchaseInvoiceService } from './purchase-invoice.service';
import { SupplierService } from '../suppliers/supplier.service';
import { BookingService } from '../bookings/booking.service';
import { AuthService } from '../../core/auth/auth.service';
import { OpenCost, PurchaseInvoice } from '../../shared/models';

/* Factuur invoeren door aan te vinken (§6.2): lopende telling, "waarschijnlijk", opslaan en de knoppen per status. */
describe('PurchaseInvoiceEditorComponent', () => {
  const open = (id: string, toInvoice: number, overrides: Partial<OpenCost> = {}): OpenCost => ({
    bookingCostId: id, bookingId: 'b-1', bookingNumber: '2027-041', fromDate: '2027-06-17', untilDate: '2027-06-17',
    names: ['Peter Jansen', 'Anna Jansen', 'Tom Jansen'], travelerCount: 4, description: 'Boottocht', supplierReference: null,
    supplierId: 's-1', supplierName: 'Plavi Tours', agreedPrice: toInvoice, alreadyInvoiced: 0, toInvoice, confirmed: true,
    ...overrides,
  });
  const invoice = (overrides: Partial<PurchaseInvoice> = {}): PurchaseInvoice => ({
    purchaseInvoiceId: 'inv-1', supplierId: 's-1', supplierName: 'Plavi Tours', invoiceNumber: 'F-1',
    invoiceDate: '2027-06-30', dueDate: null, totalAmount: 240, status: 'received', fileName: null,
    createdAt: '2027-07-01T10:00:00', createdBy: 'acc-1',
    lines: [{ purchaseInvoiceLineId: 'l-1', sequence: 1, bookingCostId: 'c-1', matchedBy: 'selected', description: null,
      amount: 240, partial: false, bookingId: 'b-1', bookingNumber: '2027-041', costDescription: 'Boottocht' }],
    linesTotal: 240, difference: 0,
    checks: [{ bookingCostId: 'c-1', bookingId: 'b-1', bookingNumber: '2027-041', description: 'Boottocht', agreedPrice: 240,
      invoicedBefore: 0, invoicedNow: 240, finalInvoice: true, difference: 0, toleranceLimit: 4.8, aboveTolerance: false,
      createdFromInvoice: false }],
    secondPersonNeeded: false, canSubmit: true, enteredBy: 'acc-1', submittedAt: null, submittedBy: null,
    approvedAt: null, approvedBy: null, rejectionReason: null, ...overrides,
  });

  let service: jasmine.SpyObj<PurchaseInvoiceService>;
  let authorities: string[];

  function setup(id: string | null, loaded?: PurchaseInvoice, costs: OpenCost[] = [], readonly = false) {
    service = jasmine.createSpyObj('PurchaseInvoiceService',
      ['getById', 'create', 'update', 'attachFile', 'file', 'submit', 'approve', 'reject', 'delete', 'openCosts']);
    service.openCosts.and.returnValue(of(costs));
    if (loaded) service.getById.and.returnValue(of(loaded));
    service.create.and.callFake(() => of(invoice()));
    service.update.and.callFake(() => of(invoice()));
    service.approve.and.returnValue(of(invoice({ status: 'approved', canSubmit: false })));
    TestBed.configureTestingModule({
      imports: [PurchaseInvoiceEditorComponent, NoopAnimationsModule],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: {
          paramMap: convertToParamMap(id ? { id } : {}),
          queryParamMap: convertToParamMap(readonly ? { readonly: 'true' } : {}) } } },
        { provide: PurchaseInvoiceService, useValue: service },
        { provide: SupplierService, useValue: { getAll: () => of([{ supplierId: 's-1', name: 'Plavi Tours', key: 'PT' }]) } },
        { provide: BookingService, useValue: { getAll: () => of([]) } },
        { provide: AuthService, useValue: {
          hasAuthority: (a: string) => authorities.includes(a), currentUser: () => ({ accountId: 'acc-1' }) } },
      ],
    });
    spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const fixture = TestBed.createComponent(PurchaseInvoiceEditorComponent);
    spyOn((fixture.componentInstance as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
    fixture.detectChanges();
    return { fixture, c: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
  }

  beforeEach(() => (authorities = ['PURCHASE_INVOICE_READ', 'PURCHASE_INVOICE_CREATE', 'PURCHASE_INVOICE_UPDATE']));

  it('inzien vanuit de lijst: alleen lezen, ook met alle rechten', () => {
    authorities = [...authorities, 'PURCHASE_INVOICE_APPROVE'];
    const { c, el } = setup('inv-1', invoice({ status: 'ready', canSubmit: true }), [], true);

    expect(c.editable()).toBeFalse();
    for (const btn of ['.save-btn', '.submit-btn', '.delete-btn', '.approve-btn', '.reject-btn']) {
      expect(el.querySelector(btn)).withContext(btn).toBeNull();
    }
  });

  it('nieuwe factuur: aanvinken vult het bedrag, telt mee en markeert de post van het restbedrag als waarschijnlijk', fakeAsync(() => {
    const costs = [open('c-1', 240), open('c-2', 480), open('c-3', 260)];
    const { c, fixture, el } = setup(null, undefined, costs);
    c.form.patchValue({ supplierId: 's-1', invoiceNumber: 'F-9', totalAmount: 500 });
    c.supplierChanged();
    tick(300);
    fixture.detectChanges();

    expect(service.openCosts).toHaveBeenCalledWith(jasmine.objectContaining({ supplierId: 's-1', invoiceId: null }));
    expect(el.querySelectorAll('.open-row').length).toBe(3);

    c.toggleCost(costs[0], true);
    fixture.detectChanges();
    expect(c.linesTotal()).toBe(240);
    expect(c.rest()).toBe(260);
    expect(c.isLikely(costs[2])).toBeTrue();
    expect(c.isLikely(costs[1])).toBeFalse();
    expect(el.querySelectorAll('.likely-badge').length).toBe(1);
    expect(el.querySelector('.tally-rest')?.textContent).toContain('260,00');

    c.toggleCost(costs[2], true);
    c.setAmount('c-3', '280');
    expect(c.rest()).toBe(-20);
    c.toggleCost(costs[2], false);
    expect(c.lines().map((l) => l.bookingCostId)).toEqual(['c-1']);
  }));

  it('opslaan stuurt regels met bedrag, deelfactuur en losse regels mee', fakeAsync(() => {
    const costs = [open('c-1', 240)];
    const { c } = setup(null, undefined, costs);
    c.form.patchValue({ supplierId: 's-1', invoiceNumber: ' F-9 ', invoiceDate: '2027-06-30', totalAmount: 255 });
    c.form.markAsDirty();
    c.toggleCost(costs[0], true);
    c.setPartial('c-1', true);
    c.openNewLine();
    c.bookingChosen({ bookingId: 'b-2', bookingNumber: '2027-052' } as never);
    c.newLineForm.patchValue({ description: 'Administratiekosten', amount: 15 });
    c.addNewLine();
    expect(c.rest()).toBe(0);

    c.save();
    tick(300);

    expect(service.create).toHaveBeenCalledOnceWith({
      supplierId: 's-1', invoiceNumber: 'F-9', invoiceDate: '2027-06-30', dueDate: null, totalAmount: 255,
      lines: [
        { bookingCostId: 'c-1', newCost: null, description: null, amount: 240, partial: true },
        { bookingCostId: null, newCost: { bookingId: 'b-2', category: 'algemeen', description: 'Administratiekosten' },
          description: 'Administratiekosten', amount: 15, partial: false },
      ],
    });
    expect(TestBed.inject(Router).navigate).toHaveBeenCalledWith(['/purchase-invoices', 'inv-1'], { replaceUrl: true });
  }));

  it('bestaande factuur: regels geladen, klaar voor goedkeuring als er niets gewijzigd is', fakeAsync(() => {
    const { c, el, fixture } = setup('inv-1', invoice());
    tick(300);
    fixture.detectChanges();

    expect(c.lines().length).toBe(1);
    expect(service.openCosts).toHaveBeenCalledWith(jasmine.objectContaining({ invoiceId: 'inv-1' }));
    expect(el.querySelector('.submit-btn')).not.toBeNull();
    expect(el.querySelector('.approve-btn')).toBeNull();

    c.setAmount('c-1', '230');
    fixture.detectChanges();
    expect(el.querySelector('.submit-btn')).toBeNull();
  }));

  it('klaar voor goedkeuring: goedkeuren alleen met PURCHASE_INVOICE_APPROVE; daarna niet meer te wijzigen', fakeAsync(() => {
    authorities = [...authorities, 'PURCHASE_INVOICE_APPROVE'];
    const { c, el, fixture } = setup('inv-1', invoice({ status: 'ready', canSubmit: false }));
    tick(300);
    fixture.detectChanges();

    (el.querySelector('.approve-btn') as HTMLButtonElement).click();
    tick();
    fixture.detectChanges();

    expect(service.approve).toHaveBeenCalledWith('inv-1');
    expect(c.editable()).toBeFalse();
    expect(c.form.disabled).toBeTrue();
    expect(el.querySelector('.save-btn')).toBeNull();
    expect(el.querySelector('.approve-btn')).toBeNull();
  }));

  it('zonder goedkeurrecht: geen knoppen om goed of af te keuren', fakeAsync(() => {
    const { el, fixture } = setup('inv-1', invoice({ status: 'ready', canSubmit: false }));
    tick(300);
    fixture.detectChanges();

    expect(el.querySelector('.approve-btn')).toBeNull();
    expect(el.querySelector('.reject-btn')).toBeNull();
  }));
});
