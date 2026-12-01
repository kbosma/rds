import { TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of } from 'rxjs';
import { BookingActivityDialogComponent } from './booking-activity-dialog.component';
import { BookingActivityService } from './booking-activity.service';
import { BookingLineDialogComponent } from './booking-line-dialog.component';
import { BookingLineService } from './booking-line.service';
import { ActivityService } from '../activities/activity.service';
import { AccommodationService } from '../accommodations/accommodation.service';
import { AccommodationSupplierService } from '../accommodations/accommodation-supplier.service';
import { SupplierService } from '../suppliers/supplier.service';
import { AuthService } from '../../core/auth/auth.service';
import { BookingActivity, BookingLine } from '../../shared/models';

/*
 * Losse activiteiten in de activiteit-dialog, en "opnemen in de lijst" bij het bewerken van een regel met een losse
 * accommodatie of activiteit: alleen met ACCOMMODATION_CREATE/ACTIVITY_CREATE.
 */
const base = { createdAt: '', createdBy: '', modifiedAt: '', modifiedBy: '', tenantOrganization: 'o' };

describe('BookingActivityDialogComponent – losse activiteit', () => {
  let activityService: jasmine.SpyObj<ActivityService>;
  let bookingActivityService: jasmine.SpyObj<BookingActivityService>;

  function setup(allowed: string[], bookingActivity?: Partial<BookingActivity>) {
    activityService = jasmine.createSpyObj('ActivityService', ['getAll', 'createUnlisted', 'addToList']);
    activityService.getAll.and.returnValue(of([]));
    activityService.createUnlisted.and.returnValue(of({ activityId: 'act-los', name: 'Kookles', description: '', activityType: 'tour', listed: false, ...base }));
    activityService.addToList.and.returnValue(of({ activityId: 'act-los', name: 'Kookles', description: '', activityType: 'tour', listed: true, ...base }));
    bookingActivityService = jasmine.createSpyObj('BookingActivityService', ['create', 'update']);
    bookingActivityService.create.and.returnValue(of({} as BookingActivity));
    TestBed.configureTestingModule({
      imports: [BookingActivityDialogComponent, NoopAnimationsModule],
      providers: [
        { provide: MatDialogRef, useValue: jasmine.createSpyObj('MatDialogRef', ['close']) },
        { provide: MAT_DIALOG_DATA, useValue: { bookingId: 'bk-1', bookingActivity } },
        { provide: ActivityService, useValue: activityService },
        { provide: BookingActivityService, useValue: bookingActivityService },
        { provide: AuthService, useValue: { hasAuthority: (a: string) => allowed.includes(a) } },
      ],
    });
    const fixture = TestBed.createComponent(BookingActivityDialogComponent);
    spyOn((fixture.componentInstance as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
    fixture.detectChanges();
    return { fixture, component: fixture.componentInstance };
  }

  function fillWhen(component: BookingActivityDialogComponent) {
    component.form.patchValue({ activityDate: '2027-06-02', fromTime: '10:00', untilTime: '12:00' });
  }

  it('maakt een losse activiteit (naam en type verplicht) en dan de boekingsactiviteit', () => {
    const { component } = setup([]);
    component.setSource('unlisted');
    fillWhen(component);
    expect(component.form.invalid).withContext('zonder naam en type').toBeTrue();

    component.form.patchValue({ unlistedName: ' Kookles ', unlistedType: 'tour', unlistedDescription: 'bij Ana' });
    component.onSubmit();

    expect(activityService.createUnlisted).toHaveBeenCalledOnceWith({ name: 'Kookles', description: 'bij Ana', activityType: 'tour' });
    expect(activityService.addToList).not.toHaveBeenCalled();
    expect(bookingActivityService.create).toHaveBeenCalledWith(jasmine.objectContaining({ activityId: 'act-los' }));
  });

  it('met ACTIVITY_CREATE en het vinkje ook in de lijst', () => {
    const { component } = setup(['ACTIVITY_CREATE']);
    component.setSource('unlisted');
    fillWhen(component);
    component.form.patchValue({ unlistedName: 'Kookles', unlistedType: 'tour', addToList: true });

    component.onSubmit();

    expect(activityService.addToList).toHaveBeenCalledOnceWith('act-los');
  });

  it('zonder ACTIVITY_CREATE geen vinkje', () => {
    const { fixture, component } = setup([]);
    component.setSource('unlisted');
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.add-to-list')).toBeNull();
  });

  it('bij bewerken van een losse activiteit: met ACTIVITY_CREATE alsnog opnemen in de lijst', () => {
    const { fixture, component } = setup(['ACTIVITY_CREATE'],
      { bookingActivityId: 'ba-1', bookingId: 'bk-1', activityId: 'act-los', activityName: 'Kookles', activityType: 'tour', activityListed: false });
    const button = fixture.nativeElement.querySelector('.add-to-list-btn') as HTMLButtonElement;
    expect(button).not.toBeNull();

    button.click();
    fixture.detectChanges();

    expect(activityService.addToList).toHaveBeenCalledOnceWith('act-los');
    expect(component.activityListed()).toBeTrue();
    expect(component.addedToList()).toBeTrue();
    expect(fixture.nativeElement.querySelector('.add-to-list-btn')).toBeNull();
  });

  it('bij bewerken zonder ACTIVITY_CREATE: geen knop', () => {
    const { fixture } = setup([],
      { bookingActivityId: 'ba-1', bookingId: 'bk-1', activityId: 'act-los', activityName: 'Kookles', activityType: 'tour', activityListed: false });

    expect(fixture.nativeElement.querySelector('.add-to-list-btn')).toBeNull();
    expect(fixture.nativeElement.querySelector('.unlisted-badge')).not.toBeNull();
  });
});

describe('BookingLineDialogComponent – losse accommodatie later opnemen', () => {
  function setup(allowed: string[]) {
    const accommodationService = jasmine.createSpyObj('AccommodationService', ['getAll', 'addToList']);
    accommodationService.addToList.and.returnValue(of({ accommodationId: 'a-los', key: 'ACC-1', name: 'Villa', listed: true, ...base }));
    const line = { bookingLineId: 'bl-1', bookingId: 'bk-1', accommodationId: 'a-los', supplierId: null,
      accommodationName: 'Villa', supplierName: null, accommodationListed: false,
      fromDate: '2027-05-01', untilDate: '2027-05-04', price: 450 } as unknown as BookingLine;
    TestBed.configureTestingModule({
      imports: [BookingLineDialogComponent, NoopAnimationsModule],
      providers: [
        { provide: MatDialogRef, useValue: jasmine.createSpyObj('MatDialogRef', ['close']) },
        { provide: MAT_DIALOG_DATA, useValue: { bookingId: 'bk-1', bookingLine: line, existingLines: [] } },
        { provide: AccommodationService, useValue: accommodationService },
        { provide: SupplierService, useValue: jasmine.createSpyObj('SupplierService', ['getAll']) },
        { provide: AccommodationSupplierService, useValue: jasmine.createSpyObj('AccommodationSupplierService', ['getAll']) },
        { provide: BookingLineService, useValue: jasmine.createSpyObj('BookingLineService', ['create', 'update']) },
        { provide: AuthService, useValue: { hasAuthority: (a: string) => allowed.includes(a) } },
      ],
    });
    const fixture = TestBed.createComponent(BookingLineDialogComponent);
    spyOn((fixture.componentInstance as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
    fixture.detectChanges();
    return { fixture, component: fixture.componentInstance, accommodationService };
  }

  it('met ACCOMMODATION_CREATE: code invullen en opnemen', () => {
    const { fixture, component, accommodationService } = setup(['ACCOMMODATION_CREATE']);
    const button = () => fixture.nativeElement.querySelector('.add-to-list-btn') as HTMLButtonElement;
    expect(button().disabled).withContext('zonder code').toBeTrue();

    component.listKey.setValue(' ACC-1 ');
    fixture.detectChanges();
    button().click();
    fixture.detectChanges();

    expect(accommodationService.addToList).toHaveBeenCalledOnceWith('a-los', 'ACC-1');
    expect(component.addedToList()).toBeTrue();
    expect(fixture.nativeElement.querySelector('.add-to-list-btn')).toBeNull();
  });

  it('zonder ACCOMMODATION_CREATE: wel de badge, geen knop; zonder leverancier staat "Geen leverancier"', () => {
    const { fixture } = setup([]);
    const el = fixture.nativeElement as HTMLElement;

    expect(el.querySelector('.unlisted-badge')).not.toBeNull();
    expect(el.querySelector('.add-to-list-btn')).toBeNull();
    expect(el.textContent).toContain('Geen leverancier');
  });
});
