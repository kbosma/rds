import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of } from 'rxjs';
import { OrganizationSettingsComponent } from './organization-settings.component';
import { OrganizationSettingsService } from './organization-settings.service';
import { DocumentTemplateService } from '../document-templates/document-template.service';
import { EmailTemplateService } from '../email-templates/email-template.service';
import { AuthService } from '../../core/auth/auth.service';
import { DocumentTemplate, EmailTemplate, OrganizationSettings } from '../../shared/models';
import { BankService } from '../purchase-invoices/bank.service';
import { PayViaRdsService } from './pay-via-rds.service';

/*
 * Organisatie-instellingen: kies de offertetemplate en de offertemail. Alleen met ORGANIZATION_SETTINGS_UPDATE kun je
 * opslaan; zonder die authority zie je de keuzes alleen.
 */
describe('OrganizationSettingsComponent', () => {
  let fixture: ComponentFixture<OrganizationSettingsComponent>;
  let component: OrganizationSettingsComponent;
  let settingsSpy: jasmine.SpyObj<OrganizationSettingsService>;

  const settings: OrganizationSettings = {
    tenantOrganization: 'o-1', quoteDocumentTemplateId: 'dt-1', quoteEmailTemplateId: null,
    depositPercentage: 25, depositWeeksBeforeDeparture: 10, balanceWeeksBeforeDeparture: 4, paymentEmailTemplateId: 'et-1',
    dietaryChangeDaysBeforeDeparture: 21, payViaRds: true, modifiedAt: null, modifiedBy: null,
  };
  const documentTemplates = [{ documentTemplateId: 'dt-1', name: 'Offerte' }, { documentTemplateId: 'dt-2', name: 'Voucher' }] as DocumentTemplate[];
  const emailTemplates = [{ emailTemplateId: 'et-1', name: 'Offertemail' }] as EmailTemplate[];

  function setup(authorities: string[]) {
    settingsSpy = jasmine.createSpyObj('OrganizationSettingsService', ['getMine', 'updateMine']);
    settingsSpy.getMine.and.returnValue(of(settings));
    settingsSpy.updateMine.and.callFake((s) => of({ ...settings, ...s, modifiedAt: '2026-11-11T10:00:00' }));
    const templateSpy = jasmine.createSpyObj('DocumentTemplateService', ['getAll']);
    templateSpy.getAll.and.returnValue(of(documentTemplates));
    const emailTemplateSpy = jasmine.createSpyObj('EmailTemplateService', ['getAll']);
    emailTemplateSpy.getAll.and.returnValue(of(emailTemplates));
    const authSpy = jasmine.createSpyObj('AuthService', ['hasAuthority', 'currentUser']);
    authSpy.currentUser.and.returnValue({ roles: [] });
    authSpy.hasAuthority.and.callFake((a: string) => authorities.includes(a));

    TestBed.configureTestingModule({
      imports: [OrganizationSettingsComponent, NoopAnimationsModule],
      providers: [
        { provide: OrganizationSettingsService, useValue: settingsSpy },
        { provide: DocumentTemplateService, useValue: templateSpy },
        { provide: EmailTemplateService, useValue: emailTemplateSpy },
        { provide: AuthService, useValue: authSpy },
        { provide: BankService, useValue: { getAccounts: () => of([{ organizationBankAccountId: 'a-1', iban: 'NL91ABNA0417164300', bic: null, accountHolder: 'Puurkroatie', isDefault: true }]) } },
      ],
    });
    fixture = TestBed.createComponent(OrganizationSettingsComponent);
    component = fixture.componentInstance;
    spyOn((component as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
    fixture.detectChanges();
    tick();
    fixture.detectChanges();
  }

  it('laadt de huidige keuzes en de templates', fakeAsync(() => {
    setup(['ORGANIZATION_SETTINGS_READ', 'ORGANIZATION_SETTINGS_UPDATE']);

    expect(component.loading()).toBeFalse();
    expect(component.documentTemplates().length).toBe(2);
    expect(component.emailTemplates().length).toBe(1);
    expect(component.form.getRawValue()).toEqual({
      quoteDocumentTemplateId: 'dt-1', quoteEmailTemplateId: null,
      depositPercentage: 25, depositWeeksBeforeDeparture: 10, balanceWeeksBeforeDeparture: 4, paymentEmailTemplateId: 'et-1',
      dietaryChangeDaysBeforeDeparture: 21, payViaRds: true,
    });
  }));

  it('slaat de gekozen templates op', fakeAsync(() => {
    setup(['ORGANIZATION_SETTINGS_READ', 'ORGANIZATION_SETTINGS_UPDATE']);
    component.form.patchValue({ quoteEmailTemplateId: 'et-1' });
    component.form.markAsDirty();

    component.save();
    tick();

    expect(settingsSpy.updateMine).toHaveBeenCalledWith({
      quoteDocumentTemplateId: 'dt-1', quoteEmailTemplateId: 'et-1',
      depositPercentage: 25, depositWeeksBeforeDeparture: 10, balanceWeeksBeforeDeparture: 4, paymentEmailTemplateId: 'et-1',
      dietaryChangeDaysBeforeDeparture: 21, payViaRds: true,
    });
    expect(component.form.pristine).toBeTrue();
    expect(component.modifiedAt()).toBe('2026-11-11T10:00:00');
  }));

  it('betalen via RDS: toont de betaalrekeningen; uitzetten en opslaan verbergt de betaalruns in het menu', fakeAsync(() => {
    setup(['ORGANIZATION_SETTINGS_READ', 'ORGANIZATION_SETTINGS_UPDATE']);
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.account-item')?.textContent).toContain('NL91ABNA0417164300');

    component.form.patchValue({ payViaRds: false });
    component.form.markAsDirty();
    component.save();
    tick();
    fixture.detectChanges();

    expect(settingsSpy.updateMine).toHaveBeenCalledWith(jasmine.objectContaining({ payViaRds: false }));
    expect(TestBed.inject(PayViaRdsService).enabled()).toBeFalse();
    expect(el.querySelector('.bank-accounts-card')).toBeNull();
  }));

  it('toont de termijn voor dieetwensen en weigert een waarde buiten 0-365', fakeAsync(() => {
    setup(['ORGANIZATION_SETTINGS_READ', 'ORGANIZATION_SETTINGS_UPDATE']);
    const el = fixture.nativeElement as HTMLElement;
    expect((el.querySelector('.dietary-change-days') as HTMLInputElement).value).toBe('21');

    for (const invalid of [-1, 366]) {
      component.form.patchValue({ dietaryChangeDaysBeforeDeparture: invalid });
      expect(component.form.controls.dietaryChangeDaysBeforeDeparture.invalid).withContext(String(invalid)).toBeTrue();
    }
    component.form.patchValue({ dietaryChangeDaysBeforeDeparture: 0 });
    expect(component.form.controls.dietaryChangeDaysBeforeDeparture.valid).toBeTrue();
  }));

  it('weigert een voorschot dat niet eerder vervalt dan het restant', fakeAsync(() => {
    setup(['ORGANIZATION_SETTINGS_READ', 'ORGANIZATION_SETTINGS_UPDATE']);
    component.form.patchValue({ depositWeeksBeforeDeparture: 4 });
    component.form.markAsDirty();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    expect(component.form.hasError('weeksOrder')).toBeTrue();
    expect(el.querySelector('.weeks-order-error')).not.toBeNull();
    expect((el.querySelector('.save-btn') as HTMLButtonElement).disabled).toBeTrue();
    component.save();
    expect(settingsSpy.updateMine).not.toHaveBeenCalled();
  }));

  it('weigert een voorschotpercentage buiten 1 tot en met 100', fakeAsync(() => {
    setup(['ORGANIZATION_SETTINGS_READ', 'ORGANIZATION_SETTINGS_UPDATE']);

    component.form.patchValue({ depositPercentage: 0 });
    expect(component.form.invalid).toBeTrue();
    component.form.patchValue({ depositPercentage: 101 });
    expect(component.form.invalid).toBeTrue();
    component.form.patchValue({ depositPercentage: 100 });
    expect(component.form.valid).toBeTrue();
  }));

  it('is alleen-lezen zonder ORGANIZATION_SETTINGS_UPDATE', fakeAsync(() => {
    setup(['ORGANIZATION_SETTINGS_READ']);
    const el = fixture.nativeElement as HTMLElement;

    expect(component.form.disabled).toBeTrue();
    expect(el.querySelector('.save-btn')).toBeNull();
    expect(el.querySelector('.read-only-note')).not.toBeNull();
    component.save();
    expect(settingsSpy.updateMine).not.toHaveBeenCalled();
  }));
});
