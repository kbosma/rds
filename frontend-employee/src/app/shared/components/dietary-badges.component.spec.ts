import { ComponentFixture, TestBed } from '@angular/core/testing';
import { DietaryBadgesComponent } from './dietary-badges.component';

describe('DietaryBadgesComponent', () => {
  let fixture: ComponentFixture<DietaryBadgesComponent>;

  function render(requirements: string[] | null, notes: string | null = null) {
    fixture = TestBed.createComponent(DietaryBadgesComponent);
    fixture.componentRef.setInput('requirements', requirements);
    fixture.componentRef.setInput('notes', notes);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('toont niets zonder dieetwensen', () => {
    expect(render([]).querySelector('.dietary-badges')).toBeNull();
    expect(render(null).querySelector('.dietary-badges')).toBeNull();
  });

  it('toont allergieën als waarschuwing vóór de diëten, met vertaalde labels', () => {
    const el = render(['vegetarisch', 'noten', 'gluten']);

    const allergies = Array.from(el.querySelectorAll('.allergy')).map((b) => b.textContent?.replace('warning', '').trim());
    expect(allergies).toEqual(['Gluten', 'Noten']);
    expect(el.querySelector('.allergy')?.classList).toContain('badge-danger');
    expect(el.querySelector('.diet')?.textContent?.trim()).toBe('Vegetarisch');
  });

  it('toont een info-icoon met de toelichting', () => {
    const el = render([], 'epipen mee');

    expect(el.querySelector('.notes-icon')).not.toBeNull();
  });
});
