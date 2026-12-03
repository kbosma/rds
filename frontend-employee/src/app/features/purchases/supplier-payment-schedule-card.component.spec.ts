import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of, throwError } from 'rxjs';
import { SupplierPaymentScheduleCardComponent } from './supplier-payment-schedule-card.component';
import { PurchaseService } from './purchase.service';
import { AuthService } from '../../core/auth/auth.service';
import { SupplierPaymentRule } from '../../shared/models';

/* Het betaalschema van een leverancier: inzien, regels toevoegen/verwijderen en opslaan (SUPPLIER_UPDATE). */
describe('SupplierPaymentScheduleCardComponent', () => {
  const rules: SupplierPaymentRule[] = [
    { percentage: 30, anchor: 'confirmation', offsetDays: 14 },
    { percentage: null, anchor: 'arrival', offsetDays: -30 },
  ];
  let purchase: jasmine.SpyObj<PurchaseService>;
  let authorities: string[];

  function setup(loaded: SupplierPaymentRule[] = rules, readOnly = false) {
    purchase = jasmine.createSpyObj('PurchaseService', ['getPaymentRules', 'savePaymentRules']);
    purchase.getPaymentRules.and.returnValue(of(loaded));
    purchase.savePaymentRules.and.callFake((_id, r) => of(r));
    TestBed.configureTestingModule({
      imports: [SupplierPaymentScheduleCardComponent, NoopAnimationsModule],
      providers: [
        { provide: PurchaseService, useValue: purchase },
        { provide: AuthService, useValue: { hasAuthority: (a: string) => authorities.includes(a) } },
      ],
    });
    const fixture = TestBed.createComponent(SupplierPaymentScheduleCardComponent);
    fixture.componentRef.setInput('supplierId', 's-1');
    fixture.componentRef.setInput('readOnly', readOnly);
    const snack = spyOn((fixture.componentInstance as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
    fixture.detectChanges();
    return { fixture, component: fixture.componentInstance, el: fixture.nativeElement as HTMLElement, snack };
  }

  beforeEach(() => (authorities = ['SUPPLIER_READ', 'SUPPLIER_UPDATE']));

  it('laadt de regels van de leverancier', () => {
    const { component, el } = setup();

    expect(purchase.getPaymentRules).toHaveBeenCalledWith('s-1');
    expect(component.rules.getRawValue()).toEqual(rules);
    expect(el.querySelectorAll('.rule').length).toBe(2);
    expect(el.querySelector('.empty')).toBeNull();
  });

  it('zonder eigen schema: uitleg over de vaste regel', () => {
    const { el } = setup([]);

    expect(el.querySelector('.empty')?.textContent).toContain('100%, 30 dagen na factuurdatum');
  });

  it('regel toevoegen en verwijderen, dan opslaan; "de rest" gaat als null mee', fakeAsync(() => {
    const { component, snack } = setup();
    component.removeRule(0);
    component.addRule();
    component.rules.at(1).patchValue({ percentage: null, anchor: 'departure', offsetDays: 30 });
    component.rules.at(0).patchValue({ percentage: 20 });

    component.save();
    tick();

    expect(purchase.savePaymentRules).toHaveBeenCalledOnceWith('s-1', [
      { percentage: 20, anchor: 'arrival', offsetDays: -30 },
      { percentage: null, anchor: 'departure', offsetDays: 30 },
    ]);
    expect(component.form.pristine).toBeTrue();
    expect(snack).toHaveBeenCalledWith('Betaalschema opgeslagen', jasmine.any(String), jasmine.any(Object));
  }));

  it('een ongeldig schema (400) geeft de melding van de server', fakeAsync(() => {
    const { component, snack } = setup();
    purchase.savePaymentRules.and.returnValue(throwError(() => ({ status: 400, error: { message: 'Samen meer dan 100%' } })));
    component.rules.at(0).patchValue({ percentage: 40 });

    component.save();
    tick();

    expect(snack).toHaveBeenCalledWith('Samen meer dan 100%', jasmine.any(String), jasmine.any(Object));
    expect(component.saving()).toBeFalse();
  }));

  it('een percentage boven 100 is ongeldig', () => {
    const { component } = setup();
    component.rules.at(0).patchValue({ percentage: 120 });
    expect(component.form.invalid).toBeTrue();
  });

  it('zonder SUPPLIER_UPDATE: alles alleen-lezen en geen knoppen', () => {
    authorities = ['SUPPLIER_READ'];
    const { component, el } = setup();
    expect(component.form.disabled).toBeTrue();
    expect(el.querySelector('.add-rule-btn')).toBeNull();
    expect(el.querySelector('.save-schedule-btn')).toBeNull();
  });

  it('in alleen-inzien: ook met SUPPLIER_UPDATE niets te wijzigen', () => {
    const { component, el } = setup(rules, true);
    expect(component.canEdit()).toBeFalse();
    expect(component.form.disabled).toBeTrue();
    expect(el.querySelector('.remove-rule-btn')).toBeNull();
  });
});
