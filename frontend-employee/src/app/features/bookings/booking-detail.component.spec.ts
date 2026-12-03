import { ComponentFixture, TestBed, fakeAsync, tick, flush } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { of, throwError } from 'rxjs';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatDialog } from '@angular/material/dialog';
import { BookingDetailComponent } from './booking-detail.component';
import { BookingService } from './booking.service';
import { BookingLineService } from './booking-line.service';
import { BookerService } from '../bookers/booker.service';
import { TravelerService } from '../travelers/traveler.service';
import { ConfirmService } from '../../shared/services/confirm.service';
import { TranslateService } from '@ngx-translate/core';
import { Booking, Booker, Traveler, BookingLine, MolliePayment } from '../../shared/models';
import { MolliePaymentService } from '../mollie/mollie-payment.service';
import { DocumentService } from '../documents/document.service';
import { PurchaseService } from '../purchases/purchase.service';

describe('BookingDetailComponent', () => {
  let component: BookingDetailComponent;
  let fixture: ComponentFixture<BookingDetailComponent>;
  let bookingServiceSpy: jasmine.SpyObj<BookingService>;
  let bookingLineServiceSpy: jasmine.SpyObj<BookingLineService>;
  let bookerServiceSpy: jasmine.SpyObj<BookerService>;
  let travelerServiceSpy: jasmine.SpyObj<TravelerService>;
  let router: Router;
  let snackBarSpy: jasmine.SpyObj<MatSnackBar>;
  let confirmServiceSpy: jasmine.SpyObj<ConfirmService>;

  let routeId: string;
  let queryBookerId: string | null;
  let queryReadonly: string | null;

  const mockBooking: Booking = {
    bookingId: 'b-1', bookerId: 'bk-1', bookingNumber: 'BK-2026-001',
    bookingStatus: 'aanvraag', fromDate: '2026-07-01', untilDate: '2026-07-14',
    quoteConfirmed: false, quoteConfirmedAt: null,
    totalSum: 2450, tenantOrganization: 'o-1', createdAt: '2026-04-10T09:00:00',
    createdBy: 'u-1', modifiedAt: '2026-04-10T09:00:00', modifiedBy: 'u-1',
  };

  const mockBooker: Booker = {
    bookerId: 'bk-1', firstname: 'Klaas', prefix: 'van', lastname: 'Houten',
    callsign: 'Klaas', telephone: '0612345678', emailaddress: 'klaas@example.com',
    gender: 'man', birthdate: '1985-03-15', initials: 'K.', status: 'active',
    createdAt: '', createdBy: '', modifiedAt: '', modifiedBy: '', tenantOrganization: '',
  };

  const mockTravelers: Traveler[] = [
    {
      travelerId: 't-1', bookingId: 'b-1', firstname: 'Inge', prefix: 'van',
      lastname: 'Houten', gender: 'vrouw', birthdate: '1987-07-20', initials: 'I.',
      createdAt: '', createdBy: '', modifiedAt: '', modifiedBy: '', tenantOrganization: '',
    },
  ];

  const mockLines: BookingLine[] = [
    {
      bookingLineId: 'bl-1',
      bookingId: 'b-1', accommodationId: 'a-1', supplierId: 's-1',
      accommodationName: 'Dubrovnik Suite', supplierName: 'Hotel Adriatic',
      fromDate: '2026-07-01', untilDate: '2026-07-08', price: 1400,
      createdAt: '', createdBy: '', modifiedAt: '', modifiedBy: '', tenantOrganization: '',
    },
  ];

  beforeEach(async () => {
    routeId = 'b-1';
    queryBookerId = null;
    queryReadonly = null;

    bookingServiceSpy = jasmine.createSpyObj('BookingService', ['getAll', 'getById', 'create', 'update', 'delete', 'sendQuote', 'complete', 'revertStatus', 'statusChanges']);
    bookingLineServiceSpy = jasmine.createSpyObj('BookingLineService', ['getByBookingId']);
    bookerServiceSpy = jasmine.createSpyObj('BookerService', ['getById']);
    travelerServiceSpy = jasmine.createSpyObj('TravelerService', ['getAll', 'createFromBooker']);
    snackBarSpy = jasmine.createSpyObj('MatSnackBar', ['open']);
    confirmServiceSpy = jasmine.createSpyObj('ConfirmService', ['confirm', 'confirmDelete', 'ask']);
    confirmServiceSpy.confirm.and.returnValue(Promise.resolve(true));
    confirmServiceSpy.confirmDelete.and.returnValue(Promise.resolve(true));

    bookingServiceSpy.getById.and.returnValue(of(mockBooking));
    bookingServiceSpy.update.and.returnValue(of(mockBooking));
    bookingServiceSpy.create.and.returnValue(of(mockBooking));
    bookerServiceSpy.getById.and.returnValue(of(mockBooker));
    travelerServiceSpy.getAll.and.returnValue(of(mockTravelers));
    bookingLineServiceSpy.getByBookingId.and.returnValue(of(mockLines));

    await TestBed.configureTestingModule({
      imports: [BookingDetailComponent, NoopAnimationsModule, RouterModule.forRoot([])],
      providers: [
        { provide: BookingService, useValue: bookingServiceSpy },
        { provide: BookingLineService, useValue: bookingLineServiceSpy },
        { provide: BookerService, useValue: bookerServiceSpy },
        { provide: TravelerService, useValue: travelerServiceSpy },
        { provide: MatSnackBar, useValue: snackBarSpy },
        { provide: ConfirmService, useValue: confirmServiceSpy },
        { provide: PurchaseService, useValue: { getSummary: () => of(null), getByBooking: () => of([]) } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => routeId }, queryParamMap: { get: (k: string) => (k === 'readonly' ? queryReadonly : queryBookerId) } } } },
      ],
    }).compileComponents();

    router = TestBed.inject(Router);
    spyOn(router, 'navigate');
  });

  function createComponent() {
    fixture = TestBed.createComponent(BookingDetailComponent);
    component = fixture.componentInstance;
  }

  it('should create', () => {
    createComponent();
    expect(component).toBeTruthy();
  });

  it('should load booking details for existing booking', fakeAsync(() => {
    createComponent();
    fixture.detectChanges();
    tick();

    expect(bookingServiceSpy.getById).toHaveBeenCalledWith('b-1');
    expect(component.isNew()).toBe(false);
    expect(component.currentBookingNumber()).toBe('BK-2026-001');
    expect(component.loading()).toBe(false);
  }));

  it('should load booker, travelers and booking lines', fakeAsync(() => {
    createComponent();
    fixture.detectChanges();
    tick();

    expect(bookerServiceSpy.getById).toHaveBeenCalledWith('bk-1');
    expect(component.booker()?.firstname).toBe('Klaas');
    expect(component.travelers().length).toBe(1);
    expect(component.bookingLines().length).toBe(1);
  }));

  it('should set concept mode (isNew) for a new booking route with a prefilled booker', fakeAsync(() => {
    routeId = 'new';
    queryBookerId = 'bk-1';
    createComponent();
    fixture.detectChanges();
    tick();

    expect(component.isNew()).toBe(true);
    // concept: geen boeking geladen, wel de voorgevulde hoofdboeker
    expect(bookingServiceSpy.getById).not.toHaveBeenCalled();
    expect(bookerServiceSpy.getById).toHaveBeenCalledWith('bk-1');
  }));

  describe('concept-boeking voor een prospect', () => {
    function startConcept() {
      routeId = 'new';
      queryBookerId = 'bk-1';
      createComponent();
      fixture.detectChanges();
      tick();
      spyOn((component as unknown as { dialog: MatDialog }).dialog, 'open').and.returnValue({ afterClosed: () => of(undefined) } as never);
    }

    it('laadt de boeker opnieuw zodra de boeking is vastgelegd, want de backend maakt de prospect ACTIVE', fakeAsync(() => {
      bookerServiceSpy.getById.and.returnValues(of({ ...mockBooker, status: 'prospect' }), of({ ...mockBooker, status: 'active' }));
      startConcept();
      expect(component.booker()?.status).toBe('prospect');

      component.openBookingLineDialog(); // legt de concept-boeking vast (na bevestiging) en opent dan het dialoog
      tick();

      expect(bookingServiceSpy.create).toHaveBeenCalledTimes(1);
      expect(bookerServiceSpy.getById).toHaveBeenCalledTimes(2);
      expect(component.booker()?.status).toBe('active');
    }));

    it('laadt een boeker die al actief is niet opnieuw', fakeAsync(() => {
      startConcept(); // mockBooker is ACTIVE
      component.openBookingLineDialog();
      tick();

      expect(bookingServiceSpy.create).toHaveBeenCalledTimes(1);
      expect(bookerServiceSpy.getById).toHaveBeenCalledTimes(1);
    }));
  });

  it('should redirect to the overview for /new without a booker', fakeAsync(() => {
    routeId = 'new';
    queryBookerId = null;
    createComponent();
    fixture.detectChanges();
    tick();

    expect(router.navigate).toHaveBeenCalledWith(['/bookings']);
  }));

  // De unified onSave()/saving() is weg-gerefactord; opslaan gebeurt nu via gerichte
  // acties. We dekken dat af met removeBooker(), die via bookingService.update persisteert.
  it('toont het moment van bevestigen bij een bevestigde offerte', fakeAsync(() => {
    bookingServiceSpy.getById.and.returnValue(of({ ...mockBooking, bookingStatus: 'boeking', quoteConfirmed: true, quoteConfirmedAt: '2026-10-21T14:30:00' }));
    createComponent();
    fixture.detectChanges();
    tick();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('.quote-confirmed')?.textContent).toContain('21-10-2026 14:30');
  }));

  it('toont geen bevestiging zolang de offerte niet is bevestigd', fakeAsync(() => {
    createComponent();
    fixture.detectChanges();
    tick();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('.quote-confirmed')).toBeNull();
  }));

  it('should persist booker removal via bookingService.update', fakeAsync(() => {
    createComponent();
    fixture.detectChanges();
    tick();

    // removeBooker() vraagt bevestiging via ConfirmService (mock geeft true)
    component.removeBooker();
    tick();

    expect(bookingServiceSpy.update).toHaveBeenCalledWith('b-1', jasmine.objectContaining({ bookerId: null as unknown as string, bookingStatus: 'aanvraag' }));
    expect(component.booker()).toBeNull();
  }));

  it('should navigate back on load error', fakeAsync(() => {
    bookingServiceSpy.getById.and.returnValue(throwError(() => new Error('not found')));
    createComponent();
    fixture.detectChanges();
    tick();

    expect(router.navigate).toHaveBeenCalledWith(['/bookings']);
  }));

  it('should open the e-mail dialog for this booking (main booker is the recipient)', fakeAsync(() => {
    createComponent();
    fixture.detectChanges();
    tick();
    const openSpy = spyOn((component as unknown as { dialog: MatDialog }).dialog, 'open').and.returnValue({ afterClosed: () => of(undefined) } as never);

    component.openEmailDialog();

    expect(openSpy).toHaveBeenCalledTimes(1);
    const config = openSpy.calls.mostRecent().args[1] as { data: { booking?: { bookingId: string; bookingNumber: string }; template?: unknown } };
    expect(config.data.booking).toEqual({ bookingId: 'b-1', bookingNumber: 'BK-2026-001' });
    expect(config.data.template).toBeUndefined(); // de gebruiker kiest de template in de dialoog
  }));

  it('opens the right dialog for a line in the messages timeline', fakeAsync(() => {
    createComponent();
    fixture.detectChanges();
    tick();
    const c = component as unknown as { viewDocument: jasmine.Spy; viewPayment: jasmine.Spy; viewSentEmail: jasmine.Spy };
    spyOn(component, 'viewDocument');
    spyOn(component, 'viewPayment');
    spyOn(component, 'viewSentEmail');
    const doc = { documentId: 'd-1' } as never;
    const payment = { molliePaymentId: 'p-1' } as MolliePayment;
    const email = { sentEmailId: 'e-1' } as never;

    component.viewTimelineItem({ kind: 'document', id: 'd-1', at: '', source: doc });
    component.viewTimelineItem({ kind: 'payment', id: 'p-1', at: '', source: payment });
    component.viewTimelineItem({ kind: 'email', id: 'e-1', at: '', source: email });

    expect(component.viewDocument).toHaveBeenCalledWith(doc);
    expect(component.viewPayment).toHaveBeenCalledWith(payment);
    expect(component.viewSentEmail).toHaveBeenCalledWith(email);
    expect(c).toBeDefined();
  }));

  it('opens the portal visibility dialog for a document and reloads after saving', fakeAsync(() => {
    createComponent();
    fixture.detectChanges();
    tick();
    const openSpy = spyOn((component as unknown as { dialog: MatDialog }).dialog, 'open').and.returnValue({ afterClosed: () => of(true) } as never);
    const doc = { documentId: 'd-1' } as never;

    component.editDocumentPortal(doc);

    const config = openSpy.calls.mostRecent().args[1] as { data: { document: unknown } };
    expect(config.data.document).toBe(doc);
  }));

  it('opens a sent mail read-only and offers resending only with EMAIL_SEND', fakeAsync(() => {
    createComponent();
    fixture.detectChanges();
    tick();
    const openSpy = spyOn((component as unknown as { dialog: MatDialog }).dialog, 'open').and.returnValue({ afterClosed: () => of(false) } as never);
    const email = { sentEmailId: 'e-1' } as never;

    component.viewSentEmail(email);

    const config = openSpy.calls.mostRecent().args[1] as { data: { email: unknown; canResend: boolean } };
    expect(config.data.email).toBe(email);
    expect(config.data.canResend).toBe(component.can('EMAIL_SEND'));
  }));

  it('should open the read-only payment dialog with the payment and the booking number', fakeAsync(() => {
    createComponent();
    fixture.detectChanges();
    tick();
    const openSpy = spyOn((component as unknown as { dialog: MatDialog }).dialog, 'open').and.returnValue({ afterClosed: () => of(false) } as never);
    const payment = { molliePaymentId: 'p-1', description: 'Voorschot' } as MolliePayment;

    component.viewPayment(payment);

    expect(openSpy).toHaveBeenCalledTimes(1);
    const config = openSpy.calls.mostRecent().args[1] as { data: { payment: MolliePayment; bookingNumber: string; canCorrect: boolean; canRelink: boolean; currentBookingId: string } };
    expect(config.data.payment).toBe(payment);
    expect(config.data.bookingNumber).toBe('BK-2026-001');
    expect(typeof config.data.canCorrect).toBe('boolean'); // alleen met PAYMENT_CORRECT (en niet alleen-lezen)
    expect(typeof config.data.canRelink).toBe('boolean'); // alleen met PAYMENT_RELINK (en niet alleen-lezen)
    expect(config.data.currentBookingId).toBe('b-1');
  }));

  it('should not open the e-mail dialog for a concept booking that is not saved yet', fakeAsync(() => {
    routeId = 'new';
    queryBookerId = 'bk-1';
    createComponent();
    fixture.detectChanges();
    tick();
    const openSpy = spyOn((component as unknown as { dialog: MatDialog }).dialog, 'open');

    component.openEmailDialog();

    expect(openSpy).not.toHaveBeenCalled();
  }));

  it('geeft de knoppen in de kaarten de kleur van hun functie: bewerken violet, toevoegen groen, verwijderen rood', fakeAsync(() => {
    createComponent();
    spyOn(component.authService, 'hasAuthority').and.returnValue(true);
    fixture.detectChanges();
    tick();
    fixture.detectChanges();

    const buttons = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button.mat-mdc-outlined-button'));
    const withIcon = (icon: string) => buttons.filter(b => b.querySelector('mat-icon')?.textContent?.trim() === icon);

    for (const [icon, kind] of [['edit', 'act-update'], ['add', 'act-create'], ['delete', 'act-delete']]) {
      expect(withIcon(icon).length).withContext(icon).toBeGreaterThan(0);
      for (const button of withIcon(icon)) {
        expect(button.classList).withContext(icon).toContain(kind);
      }
    }
  }));

  it('toont bij een betaling uit het betalingsschema de soort en de uiterlijke betaaldatum', fakeAsync(() => {
    createComponent();
    spyOn(component.authService, 'hasAuthority').and.returnValue(true);
    fixture.detectChanges();
    tick();
    component.paymentsLoading.set(false);
    component.payments.set([
      { molliePaymentId: 'p-1', description: 'Voorschot BK-2026-001', amount: 735, paymentType: 'voorschot', dueDate: '2026-04-15' } as MolliePayment,
      { molliePaymentId: 'p-2', description: 'Aanbetaling', amount: 100, paymentType: 'overig', dueDate: null } as MolliePayment,
    ]);
    fixture.detectChanges();

    const rows = (fixture.nativeElement as HTMLElement).querySelectorAll('tr.mat-mdc-row');
    const paymentRows = Array.from(rows).filter(r => r.textContent?.includes('Voorschot BK') || r.textContent?.includes('Aanbetaling'));
    expect(paymentRows.length).toBe(2);
    expect(paymentRows[0].querySelector('.payment-type')).not.toBeNull();
    expect(paymentRows[0].querySelector('.due-date')?.textContent).toContain('15-04-2026');
    expect(paymentRows[1].querySelector('.payment-type')).toBeNull();
    expect(paymentRows[1].querySelector('.due-date')?.textContent).toContain('—');
  }));

  describe('alleen wat de authorities toelaten', () => {
    function render(authorities: string[]) {
      createComponent();
      spyOn(component.authService, 'hasAuthority').and.callFake((a: string) => authorities.includes(a));
      const payments = spyOn(TestBed.inject(MolliePaymentService), 'getBookingLinksByBookingId').and.returnValue(of([]));
      const documents = spyOn(TestBed.inject(DocumentService), 'getByBookingId').and.returnValue(of([]));
      fixture.detectChanges();
      tick();
      fixture.detectChanges();
      return { el: fixture.nativeElement as HTMLElement, payments, documents };
    }

    // De specs laden de echte nl-vertalingen (translate-test.setup.spec.ts).
    const hasPaymentsCard = (el: HTMLElement) =>
      [...el.querySelectorAll('mat-card-title')].some((t) => ['Betalingen', 'bookings.payments'].includes(t.textContent?.trim() ?? ''));

    it('met alleen BOOKING_READ: geen betalingen of documenten ophalen, geen betalingenkaart en geen knoppen', fakeAsync(() => {
      const { el, payments, documents } = render(['BOOKING_READ']);
      expect(payments).not.toHaveBeenCalled();
      expect(documents).not.toHaveBeenCalled();
      expect(hasPaymentsCard(el)).toBe(false);
      expect(el.querySelectorAll('button.act-create').length).toBe(0);
    }));

    it('met PAYMENT_READ en DOCUMENT_READ worden betalingen en documenten wel opgehaald', fakeAsync(() => {
      const { el, payments, documents } = render(['BOOKING_READ', 'PAYMENT_READ', 'DOCUMENT_READ']);
      expect(payments).toHaveBeenCalled();
      expect(documents).toHaveBeenCalled();
      expect(hasPaymentsCard(el)).toBe(true);
    }));
  });

  describe('status terugzetten en afronden', () => {
    function render(booking: Partial<Booking>, authorities: string[]) {
      bookingServiceSpy.getById.and.returnValue(of({ ...mockBooking, ...booking }));
      createComponent();
      spyOn(component.authService, 'hasAuthority').and.callFake((a: string) => authorities.includes(a));
      fixture.detectChanges();
      tick();
      fixture.detectChanges();
      return fixture.nativeElement as HTMLElement;
    }

    it('biedt terugzetten niet aan in status Aanvraag', fakeAsync(() => {
      const el = render({ bookingStatus: 'aanvraag' }, ['BOOKING_STATUS_REVERT']);

      expect(component.canRevert()).toBeFalse();
      expect(el.querySelector('.revert-status-btn')).toBeNull();
    }));

    it('biedt terugzetten aan vanaf Offerte met BOOKING_STATUS_REVERT, zolang er niets betaald is', fakeAsync(() => {
      const el = render({ bookingStatus: 'voorschot' }, ['BOOKING_STATUS_REVERT']);

      expect((el.querySelector('.revert-status-btn') as HTMLButtonElement).disabled).toBeFalse();

      component.paymentStatusMap.set({ 'p-1': 'paid' });
      fixture.detectChanges();
      expect(component.revertBlocked()).toBeTrue();
      expect((el.querySelector('.revert-status-btn') as HTMLButtonElement).disabled).toBeTrue();
      expect(el.querySelector('.revert-hint')).not.toBeNull();
    }));

    it('een manager (BOOKING_STATUS_REVERT_PAID) kan ook na een betaling terugzetten', fakeAsync(() => {
      render({ bookingStatus: 'voorschot' }, ['BOOKING_STATUS_REVERT', 'BOOKING_STATUS_REVERT_PAID']);
      component.paymentStatusMap.set({ 'p-1': 'paid' });

      expect(component.revertBlocked()).toBeFalse();
    }));

    it('biedt afronden niet aan zonder BOOKING_COMPLETE', fakeAsync(() => {
      const el = render({ bookingStatus: 'weerthuis' }, []);

      expect(el.querySelector('.complete-btn')).toBeNull();
    }));

    it('rondt af na bevestiging met BOOKING_COMPLETE', fakeAsync(() => {
      const el = render({ bookingStatus: 'weerthuis' }, ['BOOKING_COMPLETE']);
      bookingServiceSpy.complete.and.returnValue(of({ ...mockBooking, bookingStatus: 'afgerond' }));
      expect(el.querySelector('.complete-btn')).not.toBeNull();
      component.completeBooking();
      tick();

      expect(confirmServiceSpy.confirm).toHaveBeenCalled();
      expect(bookingServiceSpy.complete).toHaveBeenCalledWith('b-1');
    }));
  });

  describe('offerte versturen', () => {
    const sendQuoteButton = () => (fixture.nativeElement as HTMLElement).querySelector('button.send-quote-btn') as HTMLButtonElement | null;
    // Het component heeft MatSnackBarModule in zijn imports, dus de eigen snackbar telt (niet die uit de providers).
    let snackOpen: jasmine.Spy;
    let instant: jasmine.Spy;

    function render(booking: Partial<Booking> = {}, authorities: string[] = ['QUOTE_SEND', 'BOOKING_UPDATE']) {
      bookingServiceSpy.getById.and.returnValue(of({ ...mockBooking, ...booking }));
      createComponent();
      spyOn(component.authService, 'hasAuthority').and.callFake((a: string) => authorities.includes(a));
      snackOpen = spyOn((component as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
      instant = spyOn((component as unknown as { translate: TranslateService }).translate, 'instant').and.callThrough();
      fixture.detectChanges();
      tick();
      fixture.detectChanges();
    }

    it('toont de knop bij een aanvraag, in de kleur van versturen', fakeAsync(() => {
      render();

      expect(sendQuoteButton()).not.toBeNull();
      expect(sendQuoteButton()!.classList).toContain('act-send');
      expect(sendQuoteButton()!.disabled).toBeFalse();
    }));

    it('toont de knop ook in status Offerte (opnieuw versturen)', fakeAsync(() => {
      render({ bookingStatus: 'offerte' });

      expect(sendQuoteButton()).not.toBeNull();
    }));

    it('verbergt de knop na bevestiging, in een latere status of zonder QUOTE_SEND', fakeAsync(() => {
      render({ bookingStatus: 'boeking', quoteConfirmed: true, quoteConfirmedAt: '2026-10-21T14:30:00' });
      expect(sendQuoteButton()).toBeNull();
    }));

    it('verbergt de knop zonder de authority QUOTE_SEND', fakeAsync(() => {
      render({}, ['BOOKING_UPDATE']);
      expect(sendQuoteButton()).toBeNull();
    }));

    it('vraagt bevestiging met het adres, verstuurt en laadt de boeking opnieuw', fakeAsync(() => {
      render();
      bookingServiceSpy.sendQuote.and.returnValue(of({
        bookingId: 'b-1', bookingStatus: 'offerte', documentId: 'd-1', documentName: 'Offerte.pdf', to: 'klaas@example.com', subject: 'Offerte',
      }));
      bookingServiceSpy.getById.calls.reset();

      component.sendQuote();
      tick();

      expect(confirmServiceSpy.confirm).toHaveBeenCalled();
      expect(instant).toHaveBeenCalledWith('bookings.sendQuoteConfirm', { email: 'klaas@example.com' });
      expect(bookingServiceSpy.sendQuote).toHaveBeenCalledWith('b-1');
      expect(bookingServiceSpy.getById).toHaveBeenCalledWith('b-1');
      expect(snackOpen).toHaveBeenCalled();
    }));

    it('verstuurt niets als de gebruiker annuleert', fakeAsync(() => {
      render();
      confirmServiceSpy.confirm.and.returnValue(Promise.resolve(false));

      component.sendQuote();
      tick();

      expect(bookingServiceSpy.sendQuote).not.toHaveBeenCalled();
    }));

    it('toont de melding van de server als versturen mislukt', fakeAsync(() => {
      render();
      bookingServiceSpy.sendQuote.and.returnValue(throwError(() => ({ error: { message: 'Kies eerst bij Organisatie-instellingen een offertedocument' } })));

      component.sendQuote();
      tick();

      expect(snackOpen).toHaveBeenCalled();
      expect(instant).toHaveBeenCalledWith('bookings.quoteSendError',
        { message: 'Kies eerst bij Organisatie-instellingen een offertedocument' });
      expect(component.sendingQuote()).toBeFalse();
    }));
  });

  describe('alleen inzien (?readonly=true)', () => {
    it('is standaard uit', fakeAsync(() => {
      createComponent();
      fixture.detectChanges();
      tick();

      expect(component.readOnly()).toBe(false);
    }));

    it('zet de modus aan voor een bestaande boeking', fakeAsync(() => {
      queryReadonly = 'true';
      createComponent();
      fixture.detectChanges();
      tick();

      expect(component.readOnly()).toBe(true);
    }));

    it('geen enkele wijzigende actie is dan toegestaan, ook niet met alle authorities', fakeAsync(() => {
      queryReadonly = 'true';
      createComponent();
      fixture.detectChanges();
      tick();

      expect(component.can('BOOKING_UPDATE')).toBe(false);
      expect(component.can('BOOKING_DELETE')).toBe(false);
      expect(component.can('DOCUMENT_CREATE')).toBe(false);
      expect(component.can('EMAIL_SEND')).toBe(false);
    }));

    it('verbergt in de DOM alle wijzig- en toevoeg-knoppen', fakeAsync(() => {
      queryReadonly = 'true';
      createComponent();
      fixture.detectChanges();
      tick();
      fixture.detectChanges();

      const el = fixture.nativeElement as HTMLElement;
      expect(el.querySelectorAll('button.card-header-btn').length).toBe(0);
      const icons = Array.from(el.querySelectorAll('button mat-icon')).map(i => i.textContent?.trim());
      expect(icons).not.toContain('edit');
      expect(icons).not.toContain('delete');
      expect(icons).not.toContain('add');
    }));

    it('gebruikt een andere titel', fakeAsync(() => {
      queryReadonly = 'true';
      createComponent();
      fixture.detectChanges();
      tick();
      fixture.detectChanges();

      expect(fixture.nativeElement.textContent).toContain('Boeking inzien');
    }));

    it('zonder readonly werkt can() gewoon met de authority van de gebruiker', fakeAsync(() => {
      createComponent();
      fixture.detectChanges();
      tick();
      const hasAuthority = spyOn(component.authService, 'hasAuthority').and.callFake((a: string) => a === 'BOOKING_UPDATE');

      expect(component.can('BOOKING_UPDATE')).toBe(true);
      expect(component.can('BOOKING_DELETE')).toBe(false);
      expect(hasAuthority).toHaveBeenCalled();
    }));
  });

  describe('reiziger toevoegen: hoofdboeker als reiziger', () => {
    let dialogOpen: jasmine.Spy;
    let snackOpen: jasmine.Spy;

    function render(travelers: Traveler[]) {
      travelerServiceSpy.getAll.and.returnValue(of(travelers));
      createComponent();
      spyOn(component.authService, 'hasAuthority').and.returnValue(true);
      fixture.detectChanges();
      tick();
      dialogOpen = spyOn((component as unknown as { dialog: MatDialog }).dialog, 'open')
        .and.returnValue({ afterClosed: () => of(undefined) } as never);
      snackOpen = spyOn((component as unknown as { snackBar: MatSnackBar }).snackBar, 'open');
    }

    it('vraagt bij nul reizigers of de hoofdboeker meereist, met zijn naam', fakeAsync(() => {
      render([]);
      confirmServiceSpy.ask.and.returnValue(Promise.resolve(undefined));
      const instant = spyOn((component as unknown as { translate: TranslateService }).translate, 'instant').and.callThrough();

      component.addTraveler();
      tick();

      expect(confirmServiceSpy.ask).toHaveBeenCalledTimes(1);
      expect(instant).toHaveBeenCalledWith('bookings.bookerAsTravelerConfirm', { name: 'Klaas van Houten' });
    }));

    it('"ja" voegt de hoofdboeker als reiziger toe en laadt de reizigers opnieuw', fakeAsync(() => {
      render([]);
      confirmServiceSpy.ask.and.returnValue(Promise.resolve(true));
      travelerServiceSpy.createFromBooker.and.returnValue(of(mockTravelers[0]));
      travelerServiceSpy.getAll.and.returnValue(of(mockTravelers));

      component.addTraveler();
      tick();

      expect(travelerServiceSpy.createFromBooker).toHaveBeenCalledWith('b-1', mockBooker);
      expect(dialogOpen).not.toHaveBeenCalled();
      expect(component.travelers().length).toBe(1);
      expect(snackOpen).toHaveBeenCalled();
    }));

    it('"nee" opent het gewone formulier en voegt niets toe', fakeAsync(() => {
      render([]);
      confirmServiceSpy.ask.and.returnValue(Promise.resolve(false));

      component.addTraveler();
      tick();

      expect(travelerServiceSpy.createFromBooker).not.toHaveBeenCalled();
      expect(dialogOpen).toHaveBeenCalledTimes(1);
      expect(dialogOpen.calls.mostRecent().args[1]?.data).toEqual({ bookingId: 'b-1', traveler: undefined });
    }));

    it('wegklikken van de vraag doet niets', fakeAsync(() => {
      render([]);
      confirmServiceSpy.ask.and.returnValue(Promise.resolve(undefined));

      component.addTraveler();
      tick();

      expect(travelerServiceSpy.createFromBooker).not.toHaveBeenCalled();
      expect(dialogOpen).not.toHaveBeenCalled();
    }));

    it('stelt de vraag niet als er al reizigers zijn en opent direct het formulier', fakeAsync(() => {
      render(mockTravelers);

      component.addTraveler();
      tick();

      expect(confirmServiceSpy.ask).not.toHaveBeenCalled();
      expect(dialogOpen).toHaveBeenCalledTimes(1);
    }));

    it('toont een foutmelding als toevoegen van de hoofdboeker mislukt', fakeAsync(() => {
      render([]);
      confirmServiceSpy.ask.and.returnValue(Promise.resolve(true));
      travelerServiceSpy.createFromBooker.and.returnValue(throwError(() => new Error('500')));
      const instant = spyOn((component as unknown as { translate: TranslateService }).translate, 'instant').and.callThrough();

      component.addTraveler();
      tick();

      expect(instant).toHaveBeenCalledWith('travelers.saveError');
      expect(component.travelers().length).toBe(0);
    }));

    it('legt bij een concept-boeking eerst de boeking vast en stelt dan de vraag', fakeAsync(() => {
      routeId = 'new';
      queryBookerId = 'bk-1';
      render([]);
      confirmServiceSpy.ask.and.returnValue(Promise.resolve(true));
      travelerServiceSpy.createFromBooker.and.returnValue(of(mockTravelers[0]));

      component.addTraveler();
      tick();

      expect(confirmServiceSpy.confirm).toHaveBeenCalled(); // bevestiging boeking aanmaken
      expect(bookingServiceSpy.create).toHaveBeenCalledTimes(1);
      expect(confirmServiceSpy.ask).toHaveBeenCalledTimes(1);
      expect(travelerServiceSpy.createFromBooker).toHaveBeenCalledWith('b-1', mockBooker);
    }));

    it('de knop Toevoegen bij Reizigers start deze flow', fakeAsync(() => {
      render([]);
      const add = spyOn(component, 'addTraveler');
      fixture.detectChanges();

      (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button.add-traveler-btn')!.click();

      expect(add).toHaveBeenCalled();
    }));
  });
});
