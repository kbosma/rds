import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of, throwError } from 'rxjs';
import { BookingCostDialogComponent, BookingCostDialogData } from './booking-cost-dialog.component';
import { InstallmentPaymentDialogComponent } from './installment-payment-dialog.component';
import { InstallmentEditDialogComponent } from './installment-edit-dialog.component';
import { PurchaseService } from './purchase.service';
import { SupplierService } from '../suppliers/supplier.service';
import { BookingLine, BookingActivity, Supplier } from '../../shared/models';
import { bookingCost, installment } from './purchase-test-data.spec';

/* De drie inkoopdialogen: inkooppost toevoegen/wijzigen, een betaling vastleggen en een termijn aanpassen. */
describe('Inkoopdialogen', () => {
  let purchase: jasmine.SpyObj<PurchaseService>;
  let dialogRef: jasmine.SpyObj<MatDialogRef<unknown>>;

  const line = {
    bookingLineId: 'l-1', bookingId: 'b-1', accommodationId: 'a-1', supplierId: 's-1', accommodationName: 'Villa Mare',
    supplierName: 'Hotel Adriatic', fromDate: '2027-06-01', untilDate: '2027-06-08', price: 1500,
  } as BookingLine;
  const activity = { bookingActivityId: 'ba-1', bookingId: 'b-1', activityId: 'ac-1', activityName: 'Kajakken', activityDate: '2027-06-03' } as BookingActivity;
  const suppliers = [
    { supplierId: 's-2', key: 'ZET', name: 'Zeiltocht' },
    { supplierId: 's-1', key: 'HA', name: 'Hotel Adriatic' },
  ] as Supplier[];

  function configure(component: unknown, data: unknown) {
    purchase = jasmine.createSpyObj('PurchaseService', ['create', 'update', 'attachReceipt', 'registerPayment', 'updateInstallment']);
    purchase.create.and.returnValue(of(bookingCost()));
    purchase.update.and.returnValue(of(bookingCost()));
    purchase.attachReceipt.and.returnValue(of(bookingCost()));
    purchase.registerPayment.and.returnValue(of(bookingCost()));
    purchase.updateInstallment.and.returnValue(of(bookingCost()));
    dialogRef = jasmine.createSpyObj('MatDialogRef', ['close']);
    TestBed.configureTestingModule({
      imports: [component as never, NoopAnimationsModule],
      providers: [
        { provide: PurchaseService, useValue: purchase },
        { provide: SupplierService, useValue: { getAll: () => of(suppliers) } },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: data },
      ],
    });
  }

  describe('BookingCostDialogComponent', () => {
    function setup(data: Partial<BookingCostDialogData> = {}) {
      configure(BookingCostDialogComponent, { bookingId: 'b-1', lines: [line], activities: [activity], ...data });
      const fixture = TestBed.createComponent(BookingCostDialogComponent);
      fixture.detectChanges();
      return { fixture, component: fixture.componentInstance };
    }

    it('stelt bij een regel de leverancier en omschrijving voor en sorteert de leveranciers', () => {
      const { component } = setup();

      expect(component.form.controls.part.value).toBe('line:l-1');
      expect(component.form.controls.supplierId.value).toBe('s-1');
      expect(component.form.controls.description.value).toBe('Villa Mare');
      expect(component.suppliers().map((s) => s.name)).toEqual(['Hotel Adriatic', 'Zeiltocht']);
    });

    it('op rekening: leverancier verplicht; opslaan stuurt regel, prijs en referentie', fakeAsync(() => {
      const { component } = setup();
      component.form.controls.supplierId.setValue(null);
      expect(component.form.invalid).toBeTrue();

      component.form.patchValue({ supplierId: 's-1', purchasePrice: 1000, supplierReference: 'RES-1' });
      component.save();
      tick();

      expect(purchase.create).toHaveBeenCalledOnceWith(jasmine.objectContaining({
        bookingId: 'b-1', bookingLineId: 'l-1', bookingActivityId: null, supplierId: 's-1', newSupplierName: null,
        purchaseMethod: 'on_account', purchasePrice: 1000, supplierReference: 'RES-1', directPayment: null,
      }));
      expect(dialogRef.close).toHaveBeenCalledWith(bookingCost());
    }));

    it('een losse leverancier: alleen de naam, geen id', fakeAsync(() => {
      const { component } = setup();
      component.setSupplierSource('unlisted');
      expect(component.form.controls.newSupplierName.invalid).toBeTrue();

      component.form.patchValue({ newSupplierName: '  Taxi Ivo ', purchasePrice: 80, part: 'activity:ba-1' });
      component.save();
      tick();

      expect(purchase.create).toHaveBeenCalledOnceWith(jasmine.objectContaining({
        supplierId: null, newSupplierName: 'Taxi Ivo', bookingLineId: null, bookingActivityId: 'ba-1',
      }));
    }));

    it('direct gekocht: leverancier optioneel, betaling mee en de bon wordt erbij gezet', fakeAsync(() => {
      const { component } = setup();
      component.form.controls.purchaseMethod.setValue('direct');
      component.form.patchValue({ supplierId: null, purchasePrice: 25, paymentMethod: 'pin', paymentDate: '2026-12-02' });
      expect(component.form.valid).toBeTrue();
      const file = new File(['x'], 'bon.jpg', { type: 'image/jpeg' });
      component.onReceiptSelected({ target: { files: [file] } } as unknown as Event);
      purchase.create.and.returnValue(of(bookingCost({
        purchaseMethod: 'direct',
        installments: [installment({ payments: [{ supplierPaymentId: 'p-9' } as never] })],
      })));

      component.save();
      tick();

      expect(purchase.create).toHaveBeenCalledOnceWith(jasmine.objectContaining({
        purchaseMethod: 'direct', supplierReference: null, directPayment: { paymentMethod: 'pin', paymentDate: '2026-12-02' },
      }));
      expect(purchase.attachReceipt).toHaveBeenCalledOnceWith('p-9', file);
    }));

    it('niet ingekocht: prijs wordt 0 en er is geen leverancier', fakeAsync(() => {
      const { component } = setup();
      component.form.controls.purchaseMethod.setValue('none');
      expect(component.form.controls.purchasePrice.value).toBe(0);

      component.save();
      tick();

      expect(purchase.create).toHaveBeenCalledOnceWith(jasmine.objectContaining({ purchaseMethod: 'none', supplierId: null, purchasePrice: 0 }));
    }));

    it('wijzigen: een losse leverancier staat toch in de keuzelijst en update wordt aangeroepen', fakeAsync(() => {
      const cost = bookingCost({ supplierId: 's-x', supplierName: 'Taxi Ivo', supplierListed: false });
      const { component } = setup({ cost });
      expect(component.isEdit).toBeTrue();
      expect(component.suppliers().some((s) => s.supplierId === 's-x')).toBeTrue();

      component.form.patchValue({ purchasePrice: 1100 });
      component.save();
      tick();

      expect(purchase.update).toHaveBeenCalledOnceWith('c-1', jasmine.objectContaining({ supplierId: 's-x', purchasePrice: 1100 }));
    }));

    it('een fout van de server houdt de dialoog open en meldt het', fakeAsync(() => {
      const { component } = setup();
      const snack = spyOn((component as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
      purchase.create.and.returnValue(throwError(() => ({ error: { message: 'Leverancier hoort niet bij deze organisatie' } })));
      component.form.patchValue({ purchasePrice: 10 });

      component.save();
      tick();

      expect(dialogRef.close).not.toHaveBeenCalled();
      expect(component.saving()).toBeFalse();
      expect(snack).toHaveBeenCalledWith('Leverancier hoort niet bij deze organisatie', jasmine.any(String), jasmine.any(Object));
    }));
  });

  describe('InstallmentPaymentDialogComponent', () => {
    it('stelt het openstaande bedrag voor en zet de bon bij de nieuwste betaling', fakeAsync(() => {
      configure(InstallmentPaymentDialogComponent, { installment: installment({ amount: 300, paidAmount: 100 }) });
      const fixture = TestBed.createComponent(InstallmentPaymentDialogComponent);
      fixture.detectChanges();
      const component = fixture.componentInstance;
      expect(component.form.controls.amount.value).toBe(200);

      purchase.registerPayment.and.returnValue(of(bookingCost({
        installments: [installment({ payments: [{ supplierPaymentId: 'p-1' } as never, { supplierPaymentId: 'p-2' } as never] })],
      })));
      const file = new File(['x'], 'bon.pdf', { type: 'application/pdf' });
      component.onReceiptSelected({ target: { files: [file] } } as unknown as Event);
      component.form.patchValue({ paymentDate: '2026-12-03', note: 'Restant' });
      component.save();
      tick();

      expect(purchase.registerPayment).toHaveBeenCalledOnceWith('i-1',
        { amount: 200, paymentDate: '2026-12-03', paymentMethod: 'transfer', note: 'Restant' });
      expect(purchase.attachReceipt).toHaveBeenCalledOnceWith('p-2', file);
      expect(dialogRef.close).toHaveBeenCalled();
    }));
  });

  describe('InstallmentEditDialogComponent', () => {
    function setup(isLast: boolean) {
      configure(InstallmentEditDialogComponent, { installment: installment(), isLast });
      const fixture = TestBed.createComponent(InstallmentEditDialogComponent);
      fixture.detectChanges();
      return fixture.componentInstance;
    }

    it('het laatste termijn is de rest: alleen de datum is te wijzigen', fakeAsync(() => {
      const component = setup(true);
      expect(component.form.controls.amount.disabled).toBeTrue();

      component.form.patchValue({ dueDate: '2027-01-15' });
      component.save();
      tick();

      expect(purchase.updateInstallment).toHaveBeenCalledOnceWith('i-1', { dueDate: '2027-01-15', amount: 300 });
      expect(dialogRef.close).toHaveBeenCalled();
    }));

    it('een eerder termijn: ook het bedrag', fakeAsync(() => {
      const component = setup(false);
      component.form.patchValue({ amount: 250 });
      component.save();
      tick();

      expect(purchase.updateInstallment).toHaveBeenCalledOnceWith('i-1', { dueDate: '2026-12-17', amount: 250 });
    }));
  });
});
