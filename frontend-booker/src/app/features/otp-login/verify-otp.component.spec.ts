import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';
import { BookerAuthService } from '../../core/auth/booker-auth.service';
import { VerifyOtpComponent } from './verify-otp.component';

describe('VerifyOtpComponent', () => {
  function setup(verifyOtp = jasmine.createSpy('verifyOtp').and.returnValue(of(undefined))) {
    TestBed.configureTestingModule({
      imports: [VerifyOtpComponent],
      providers: [
        provideRouter([]),
        provideNoopAnimations(),
        { provide: BookerAuthService, useValue: { verifyOtp } },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap({ email: 'linda@example.com', booking: 'BK-2026-001' }) } },
        },
      ],
    });
    const router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
    const fixture = TestBed.createComponent(VerifyOtpComponent);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const submit = () => el.querySelector('button[type=submit]') as HTMLButtonElement;
    return { fixture, el, submit, verifyOtp, router };
  }

  it('toont naar welk e-mailadres de code is gestuurd', () => {
    const { el } = setup();
    expect(el.querySelector('.sent-to')?.textContent).toContain('De code is verstuurd naar');
    expect(el.querySelector('.sent-to-email')?.textContent).toContain('linda@example.com');
  });

  it('houdt de knop uit tot er precies 6 cijfers staan', () => {
    const { fixture, submit } = setup();
    expect(submit().disabled).toBeTrue();

    fixture.componentInstance.form.setValue({ code: '12a456' });
    fixture.detectChanges();
    expect(submit().disabled).toBeTrue();

    fixture.componentInstance.form.setValue({ code: '123456' });
    fixture.detectChanges();
    expect(submit().disabled).toBeFalse();
  });

  it('controleert de code en gaat naar het dashboard', () => {
    const { fixture, verifyOtp, router } = setup();
    fixture.componentInstance.form.setValue({ code: '123456' });

    fixture.componentInstance.onVerify();

    expect(verifyOtp).toHaveBeenCalledWith('linda@example.com', 'BK-2026-001', '123456');
    expect(router.navigate).toHaveBeenCalledWith(['/dashboard']);
  });

  it('toont een foutmelding bij een ongeldige code', () => {
    const { fixture, el } = setup(jasmine.createSpy('verifyOtp').and.returnValue(throwError(() => new Error('401'))));
    fixture.componentInstance.form.setValue({ code: '000000' });

    fixture.componentInstance.onVerify();
    fixture.detectChanges();

    expect(el.querySelector('.error-banner')?.textContent).toContain('Ongeldige of verlopen verificatiecode');
  });
});
