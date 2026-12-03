import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of, throwError } from 'rxjs';
import { BookingPurchaseCardComponent } from './booking-purchase-card.component';
import { PurchaseService } from './purchase.service';
import { AuthService } from '../../core/auth/auth.service';
import { BookingCostDialogComponent } from './booking-cost-dialog.component';
import { InstallmentPaymentDialogComponent } from './installment-payment-dialog.component';
import { InstallmentEditDialogComponent } from './installment-edit-dialog.component';
import { bookingCost, summary } from './purchase-test-data.spec';

/*
 * De inkoopkaart op de boeking: totalen, lampjes, onderdelen met inkoopposten, termijnen en betalingen, en de acties
 * (bevestigen met dekkingscontrole, betalen, vrijgeven, verwijderen). Knoppen volgen de PURCHASE_*-authorities.
 */
describe('BookingPurchaseCardComponent', () => {
  let purchase: jasmine.SpyObj<PurchaseService>;
  let dialogResult: unknown;
  let dialogOpen: jasmine.Spy;
  let snack: jasmine.Spy;
  let authorities: string[];

  function setup(): { fixture: ComponentFixture<BookingPurchaseCardComponent>; component: BookingPurchaseCardComponent; el: HTMLElement } {
    purchase = jasmine.createSpyObj('PurchaseService', [
      'getSummary', 'getByBooking', 'coverageCheck', 'confirm', 'delete', 'releaseInstallment', 'deletePayment',
      'attachReceipt', 'receipt',
    ]);
    purchase.getSummary.and.returnValue(of(summary()));
    purchase.getByBooking.and.returnValue(of([bookingCost()]));
    purchase.confirm.and.returnValue(of(bookingCost()));
    purchase.delete.and.returnValue(of(void 0));
    purchase.releaseInstallment.and.returnValue(of(bookingCost()));
    purchase.deletePayment.and.returnValue(of(bookingCost()));
    purchase.attachReceipt.and.returnValue(of(bookingCost()));

    TestBed.configureTestingModule({
      imports: [BookingPurchaseCardComponent, NoopAnimationsModule],
      providers: [
        { provide: PurchaseService, useValue: purchase },
        { provide: AuthService, useValue: { hasAuthority: (a: string) => authorities.includes(a) } },
      ],
    });
    const fixture = TestBed.createComponent(BookingPurchaseCardComponent);
    fixture.componentRef.setInput('bookingId', 'b-1');
    const component = fixture.componentInstance;
    const internals = component as unknown as { dialog: MatDialog; snackBar: MatSnackBar };
    dialogOpen = spyOn(internals.dialog, 'open').and.callFake(() => ({ afterClosed: () => of(dialogResult) }) as never);
    snack = spyOn(internals.snackBar, 'open');
    fixture.detectChanges();
    return { fixture, component, el: fixture.nativeElement };
  }

  beforeEach(() => {
    authorities = ['PURCHASE_READ', 'PURCHASE_CREATE', 'PURCHASE_UPDATE', 'PURCHASE_DELETE'];
    dialogResult = undefined;
  });

  it('laadt het overzicht en de inkoopposten van de boeking en toont totalen, lampjes en de post', () => {
    const { el } = setup();

    expect(purchase.getSummary).toHaveBeenCalledWith('b-1');
    expect(purchase.getByBooking).toHaveBeenCalledWith('b-1');
    expect(el.querySelectorAll('.total').length).toBe(6);
    expect(el.querySelector('.light-coverage')?.className).toContain('badge-danger');
    expect(el.querySelector('.cost .cost-title')?.textContent).toContain('Hotel Adriatic');
    expect(el.querySelector('.confirm-btn')).toBeNull(); // al bevestigd
  });

  it('zonder schrijfrechten zijn er geen knoppen', () => {
    authorities = ['PURCHASE_READ'];
    const { el, component, fixture } = setup();
    component.toggle('c-1');
    fixture.detectChanges();

    expect(el.querySelector('.add-cost-btn')).toBeNull();
    expect(el.querySelector('.edit-btn')).toBeNull();
    expect(el.querySelector('.delete-btn')).toBeNull();
    expect(el.querySelector('.pay-btn')).toBeNull();
    expect(el.querySelectorAll('tr.installment').length).toBe(2);
  });

  it('uitklappen toont de termijnen met betaal-, vrijgeef- en wijzigknop', () => {
    const { el, component, fixture } = setup();
    component.toggle('c-1');
    fixture.detectChanges();

    expect(el.querySelectorAll('tr.installment').length).toBe(2);
    expect(el.querySelectorAll('.pay-btn').length).toBe(2);
    expect(el.querySelectorAll('.release-btn').length).toBe(2);
  });

  it('een losse leverancier krijgt een badge', () => {
    const { el, fixture } = setup();
    purchase.getByBooking.and.returnValue(of([bookingCost({ supplierListed: false })]));
    fixture.componentInstance.load();
    fixture.detectChanges();

    expect(el.querySelector('.unlisted-badge')).not.toBeNull();
  });

  describe('bevestigen', () => {
    function estimated() {
      purchase.getSummary.and.returnValue(of(summary({
        parts: [{ ...summary().parts[0], costs: [{ ...summary().parts[0].costs[0], priceStatus: 'estimated' }] }],
      })));
    }

    it('zonder dekkingswaarschuwing meteen bevestigen en de termijnen tonen', fakeAsync(() => {
      const { component, el, fixture } = setup();
      estimated();
      component.load();
      fixture.detectChanges();
      purchase.coverageCheck.and.returnValue(of({ receivedFromBooker: 2000, paidToSuppliers: 0, committedToSuppliers: 0, thisCost: 1000, warning: false }));

      (el.querySelector('.confirm-btn') as HTMLButtonElement).click();
      tick();

      expect(dialogOpen).not.toHaveBeenCalled();
      expect(purchase.confirm).toHaveBeenCalledOnceWith('c-1', false);
      expect(component.expanded().has('c-1')).toBeTrue();
    }));

    it('bij te weinig ontvangen eerst waarschuwen; doorgaan bevestigt met akkoord', fakeAsync(() => {
      const { component } = setup();
      purchase.coverageCheck.and.returnValue(of({ receivedFromBooker: 450, paidToSuppliers: 0, committedToSuppliers: 0, thisCost: 1000, warning: true }));
      dialogResult = true;

      component.confirm(summary().parts[0].costs[0]);
      tick();

      expect(dialogOpen).toHaveBeenCalledTimes(1);
      expect(purchase.confirm).toHaveBeenCalledOnceWith('c-1', true);
    }));

    it('de waarschuwing annuleren bevestigt niets', fakeAsync(() => {
      const { component } = setup();
      purchase.coverageCheck.and.returnValue(of({ receivedFromBooker: 0, paidToSuppliers: 0, committedToSuppliers: 0, thisCost: 1000, warning: true }));
      dialogResult = false;

      component.confirm(summary().parts[0].costs[0]);
      tick();

      expect(purchase.confirm).not.toHaveBeenCalled();
      expect(component.busy()).toBeFalse();
    }));

    it('een fout van de server wordt gemeld', fakeAsync(() => {
      const { component } = setup();
      purchase.coverageCheck.and.returnValue(throwError(() => ({ error: { message: 'Kapot' } })));

      component.confirm(summary().parts[0].costs[0]);
      tick();

      expect(snack).toHaveBeenCalledWith('Kapot', jasmine.any(String), jasmine.any(Object));
    }));
  });

  it('verwijderen na bevestigen; geblokkeerd (409) geeft een eigen melding', fakeAsync(() => {
    const { component } = setup();
    dialogResult = true;
    component.deleteCost(summary().parts[0].costs[0]);
    tick();
    expect(purchase.delete).toHaveBeenCalledOnceWith('c-1');
    expect(purchase.getSummary).toHaveBeenCalledTimes(2);

    purchase.delete.and.returnValue(throwError(() => ({ status: 409 })));
    component.deleteCost(summary().parts[0].costs[0]);
    tick();
    expect(snack).toHaveBeenCalledWith('Kan niet verwijderd worden: er is al iets aan de leverancier betaald. Dat blijft bewaard als geschiedenis.', jasmine.any(String), jasmine.any(Object));
  }));

  it('de dialogen openen met de juiste gegevens en herladen na opslaan', fakeAsync(() => {
    const { component } = setup();
    const cost = bookingCost();
    dialogResult = cost;

    component.addCost();
    component.editCost(cost);
    component.registerPayment(cost.installments[0]);
    component.editInstallment(cost.installments[1], true);
    tick();

    expect(dialogOpen.calls.argsFor(0)[0]).toBe(BookingCostDialogComponent);
    expect(dialogOpen.calls.argsFor(1)[1].data.cost).toBe(cost);
    expect(dialogOpen.calls.argsFor(2)[0]).toBe(InstallmentPaymentDialogComponent);
    expect(dialogOpen.calls.argsFor(3)[0]).toBe(InstallmentEditDialogComponent);
    expect(dialogOpen.calls.argsFor(3)[1].data.isLast).toBeTrue();
    expect(purchase.getSummary).toHaveBeenCalledTimes(5);
  }));

  it('vrijgeven, betaling verwijderen en een bon toevoegen roepen de API aan', fakeAsync(() => {
    const { component } = setup();
    component.release(bookingCost().installments[0]);
    dialogResult = true;
    component.deletePayment('p-1');

    const input = document.createElement('input');
    spyOn(input, 'click');
    component.pickReceipt('p-1', input);
    const file = new File(['x'], 'bon.pdf', { type: 'application/pdf' });
    component.onReceiptChosen({ target: { files: [file] } } as unknown as Event);
    tick();

    expect(purchase.releaseInstallment).toHaveBeenCalledOnceWith('i-1');
    expect(purchase.deletePayment).toHaveBeenCalledOnceWith('p-1');
    expect(input.click).toHaveBeenCalled();
    expect(purchase.attachReceipt).toHaveBeenCalledOnceWith('p-1', file);
  }));
});
