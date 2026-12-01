import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';
import { DIETARY, NOW, portalServiceSpy, storeSetup } from '../../testing/portal-fixtures';
import { PortalStore } from '../../core/portal/portal.store';
import { PortalService } from '../../core/portal/portal.service';
import { PortalDietary } from '../../shared/models/portal.models';
import { DietaryCardComponent } from './dietary-card.component';
import { DietaryDialogComponent } from './dietary-dialog.component';

const text = (e: Element | null) => (e?.textContent ?? '').replace(/\s+/g, ' ');

describe('DietaryCardComponent', () => {
  function render(service = portalServiceSpy()) {
    const s = storeSetup(NOW, service);
    TestBed.configureTestingModule({ imports: [DietaryCardComponent], providers: [...s.providers, provideNoopAnimations()] });
    const store = TestBed.inject(PortalStore);
    store.init();
    const fixture = TestBed.createComponent(DietaryCardComponent);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement, store };
  }

  it('toont per reiziger de keuzes: allergieën als waarschuwing, daarna diëten en de toelichting', () => {
    const { el } = render();
    const rows = el.querySelectorAll('.row');

    expect(rows.length).toBe(2);
    expect(text(rows[0].querySelector('.allergy'))).toContain('Noten');
    expect(text(rows[0].querySelector('.diet'))).toContain('Vegetarisch');
    expect(text(rows[0].querySelector('.notes'))).toContain('epipen mee');
    expect(text(rows[1])).toContain('Geen dieetwensen opgegeven');
  });

  it('toont tot wanneer de boeker kan wijzigen en een knop per reiziger', () => {
    const { el } = render();

    expect(text(el.querySelector('.deadline'))).toContain('U kunt dit wijzigen tot en met 27 mei 2027');
    expect(el.querySelectorAll('button.edit').length).toBe(2);
  });

  it('na de termijn alleen-lezen: geen knoppen en een verwijzing naar de organisatie', () => {
    const service = portalServiceSpy();
    service.getDietary.and.returnValue(of({ ...DIETARY, changeable: false }));
    const { el } = render(service);

    expect(el.querySelectorAll('button.edit').length).toBe(0);
    expect(text(el.querySelector('.deadline'))).toContain('Wijzigen kan niet meer');
  });

  it('zonder vertrekdatum: altijd te wijzigen', () => {
    const service = portalServiceSpy();
    service.getDietary.and.returnValue(of({ ...DIETARY, lastChangeDate: null }));
    const { el } = render(service);

    expect(text(el.querySelector('.deadline'))).toContain('U kunt dit altijd wijzigen');
  });

  it('ververst na een weigering (termijn voorbij) de kaart', () => {
    const { fixture, el, store } = render();
    const dialog = fixture.debugElement.injector.get(MatDialog);
    spyOn(dialog, 'open').and.returnValue({ afterClosed: () => of('closed') } as MatDialogRef<DietaryDialogComponent, PortalDietary | 'closed'>);
    spyOn(store, 'reload');

    (el.querySelector('button.edit') as HTMLButtonElement).click();

    expect(store.reload).toHaveBeenCalledWith('dietary');
  });

  it('neemt na opslaan in de dialog de bijgewerkte dieetwensen over', () => {
    const { fixture, el, store } = render();
    const updated: PortalDietary = { ...DIETARY, travelers: [{ ...DIETARY.travelers[1], dietaryRequirements: ['halal'] }] };
    const dialog = fixture.debugElement.injector.get(MatDialog);
    spyOn(dialog, 'open').and.returnValue({ afterClosed: () => of(updated) } as MatDialogRef<DietaryDialogComponent, PortalDietary | 'closed'>);

    (el.querySelector('button.edit') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(dialog.open).toHaveBeenCalled();
    expect(store.dietary.data()).toEqual(updated);
  });
});

describe('DietaryDialogComponent', () => {
  function render(service = portalServiceSpy()) {
    const close = jasmine.createSpy('close');
    TestBed.configureTestingModule({
      imports: [DietaryDialogComponent],
      providers: [
        provideNoopAnimations(),
        { provide: PortalService, useValue: service },
        { provide: MAT_DIALOG_DATA, useValue: DIETARY.travelers[0] },
        { provide: MatDialogRef, useValue: { close } },
      ],
    });
    const fixture = TestBed.createComponent(DietaryDialogComponent);
    fixture.detectChanges();
    return { fixture, component: fixture.componentInstance, el: fixture.nativeElement as HTMLElement, service, close };
  }

  it('toont de privacy-uitleg en de huidige keuzes, gesplitst in dieet en allergie', () => {
    const { component, el } = render();

    expect(text(el.querySelector('.privacy'))).toContain('Invullen is vrijwillig');
    expect(component.form.controls.diets.value).toEqual(['vegetarisch']);
    expect(component.form.controls.allergies.value).toEqual(['noten']);
    expect(component.form.controls.dietaryNotes.value).toBe('epipen mee');
  });

  it('slaat alle keuzes en de opgeschoonde toelichting op en sluit met het resultaat', () => {
    const { component, service, close } = render();
    component.form.patchValue({ diets: ['halal'], allergies: ['pinda', 'ei'], dietaryNotes: '  ernstig  ' });

    component.save();

    expect(service.updateDietary).toHaveBeenCalledWith('t1', { dietaryRequirements: ['halal', 'pinda', 'ei'], dietaryNotes: 'ernstig' });
    expect(close).toHaveBeenCalledWith(DIETARY);
  });

  it('stuurt een lege toelichting als null', () => {
    const { component, service } = render();
    component.form.patchValue({ dietaryNotes: '   ' });

    component.save();

    expect(service.updateDietary).toHaveBeenCalledWith('t1', jasmine.objectContaining({ dietaryNotes: null }));
  });

  it('zegt bij een weigering (termijn voorbij) dat wijzigen niet meer kan, en sluit met "closed"', () => {
    const service = portalServiceSpy();
    service.updateDietary.and.returnValue(throwError(() => ({ status: 400 })));
    const { fixture, component, el, close } = render(service);

    component.save();
    fixture.detectChanges();

    expect(text(el.querySelector('.error'))).toContain('Wijzigen kan niet meer');
    expect((el.querySelector('button.save') as HTMLButtonElement).disabled).toBeTrue();
    component.cancel();
    expect(close).toHaveBeenCalledWith('closed');
  });

  it('toont bij een andere fout "probeer het opnieuw" en blijft open', () => {
    const service = portalServiceSpy();
    service.updateDietary.and.returnValue(throwError(() => ({ status: 0 })));
    const { fixture, component, el, close } = render(service);

    component.save();
    fixture.detectChanges();

    expect(text(el.querySelector('.error'))).toContain('Opslaan is niet gelukt');
    expect(close).not.toHaveBeenCalled();
  });

  it('keurt een toelichting langer dan 500 tekens af', () => {
    const { component } = render();
    component.form.patchValue({ dietaryNotes: 'x'.repeat(501) });

    expect(component.form.invalid).toBeTrue();
  });
});
