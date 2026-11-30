import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';
import { BookerAuthService } from '../../core/auth/booker-auth.service';
import { RequestOtpComponent } from './request-otp.component';

describe('RequestOtpComponent', () => {
  function setup(requestOtp = jasmine.createSpy('requestOtp').and.returnValue(of(undefined))) {
    TestBed.configureTestingModule({
      imports: [RequestOtpComponent],
      providers: [
        provideRouter([]),
        provideNoopAnimations(),
        { provide: BookerAuthService, useValue: { requestOtp } },
      ],
    });
    const fixture = TestBed.createComponent(RequestOtpComponent);
    fixture.detectChanges();
    const router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
    const el = fixture.nativeElement as HTMLElement;
    const submit = () => el.querySelector('button[type=submit]') as HTMLButtonElement;
    return { fixture, el, submit, requestOtp, router };
  }

  it('houdt de knop uit zolang e-mailadres of boekingnummer ontbreekt of ongeldig is', () => {
    const { fixture, submit } = setup();
    expect(submit().disabled).toBeTrue();

    fixture.componentInstance.form.setValue({ emailaddress: 'geen-mail', bookingNumber: 'BK-2026-001' });
    fixture.detectChanges();
    expect(submit().disabled).toBeTrue();

    fixture.componentInstance.form.setValue({ emailaddress: 'linda@example.com', bookingNumber: 'BK-2026-001' });
    fixture.detectChanges();
    expect(submit().disabled).toBeFalse();
  });

  it('vraagt geen code aan bij ongeldige invoer', () => {
    const { fixture, requestOtp } = setup();
    fixture.componentInstance.onRequestOtp();
    expect(requestOtp).not.toHaveBeenCalled();
  });

  it('vraagt de code aan met een opgeschoond boekingnummer en gaat naar het invoerscherm', () => {
    const { fixture, requestOtp, router } = setup();
    fixture.componentInstance.form.setValue({ emailaddress: 'linda@example.com', bookingNumber: ' BK-2026-001 ' });

    fixture.componentInstance.onRequestOtp();

    expect(requestOtp).toHaveBeenCalledWith('linda@example.com', 'BK-2026-001');
    expect(router.navigate).toHaveBeenCalledWith(['/verify'], {
      queryParams: { email: 'linda@example.com', booking: 'BK-2026-001' },
    });
  });

  it('toont bij een fout dezelfde melding als bij succes (niets prijsgeven over bestaande adressen)', () => {
    const { fixture, el } = setup(jasmine.createSpy('requestOtp').and.returnValue(throwError(() => new Error('404'))));
    fixture.componentInstance.form.setValue({ emailaddress: 'onbekend@example.com', bookingNumber: 'BK-0000-000' });

    fixture.componentInstance.onRequestOtp();
    fixture.detectChanges();

    expect(el.querySelector('.success-banner')?.textContent).toContain('Verificatiecode is verzonden');
  });

  it('toont bij het boekingnummer waar de boeker het kan vinden', () => {
    const { el } = setup();
    expect(el.textContent).toContain('Dit staat in uw boekingsbevestiging');
  });
});
