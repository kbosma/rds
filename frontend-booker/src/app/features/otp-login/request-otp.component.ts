import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { BookerAuthService } from '../../core/auth/booker-auth.service';
import { LoginShellComponent } from './login-shell.component';
import { FORM_FIELDS } from '../../shared/form-fields';

@Component({
  selector: 'app-request-otp',
  standalone: true,
  providers: [FORM_FIELDS],
  imports: [
    ReactiveFormsModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatIconModule,
    MatProgressSpinnerModule,
    LoginShellComponent,
    TranslatePipe,
  ],
  template: `
    <app-login-shell [instruction]="'auth.instruction' | translate">
      @if (notice()) {
        <div class="success-banner" role="status">
          <mat-icon>check_circle</mat-icon>
          <span>{{ notice() }}</span>
        </div>
      }
      <form [formGroup]="form" (ngSubmit)="onRequestOtp()">
        <mat-form-field class="full-width">
          <mat-label>{{ 'auth.emailAddress' | translate }}</mat-label>
          <mat-icon matPrefix>email</mat-icon>
          <input matInput type="email" formControlName="emailaddress" autocomplete="email" />
          @if (form.controls.emailaddress.hasError('required')) {
            <mat-error>{{ 'auth.required' | translate }}</mat-error>
          } @else if (form.controls.emailaddress.hasError('email')) {
            <mat-error>{{ 'auth.emailInvalid' | translate }}</mat-error>
          }
        </mat-form-field>
        <mat-form-field class="full-width">
          <mat-label>{{ 'auth.bookingNumber' | translate }}</mat-label>
          <mat-icon matPrefix>confirmation_number</mat-icon>
          <input matInput formControlName="bookingNumber" autocomplete="off" placeholder="BK-2026-001" />
          @if (form.controls.bookingNumber.hasError('required') && form.controls.bookingNumber.touched) {
            <mat-error>{{ 'auth.required' | translate }}</mat-error>
          } @else {
            <mat-hint>{{ 'auth.bookingNumberHint' | translate }}</mat-hint>
          }
        </mat-form-field>
        <button mat-raised-button color="primary" type="submit" class="full-width submit-btn"
                [disabled]="loading() || form.invalid">
          @if (loading()) {
            <mat-spinner diameter="20"></mat-spinner>
          } @else {
            <ng-container><mat-icon>send</mat-icon> {{ 'auth.requestCode' | translate }}</ng-container>
          }
        </button>
      </form>
    </app-login-shell>
  `,
  styles: [`
    .full-width { width: 100%; }
    mat-form-field + mat-form-field { margin-top: 8px; }
    .success-banner {
      display: flex;
      align-items: center;
      gap: 8px;
      margin-bottom: 16px;
      padding: 12px 16px;
      border-radius: 8px;
      font-size: 14px;
      color: #2e7d32;
      background-color: #e8f5e9;
    }
    .success-banner mat-icon { width: 20px; height: 20px; font-size: 20px; }
    .submit-btn { height: 48px; margin-top: 16px; font-size: 14px; font-weight: 500; letter-spacing: 0.5px; }
  `],
})
export class RequestOtpComponent {
  private authService = inject(BookerAuthService);
  private router = inject(Router);
  private translate = inject(TranslateService);
  private fb = inject(FormBuilder);

  form = this.fb.nonNullable.group({
    emailaddress: ['', [Validators.required, Validators.email]],
    bookingNumber: ['', Validators.required],
  });
  loading = signal(false);
  notice = signal('');

  onRequestOtp() {
    if (this.form.invalid || this.loading()) {
      this.form.markAllAsTouched();
      return;
    }
    const emailaddress = this.form.controls.emailaddress.value.trim();
    const bookingNumber = this.form.controls.bookingNumber.value.trim();
    this.loading.set(true);
    this.notice.set('');
    this.authService.requestOtp(emailaddress, bookingNumber).subscribe({
      next: () => {
        this.loading.set(false);
        this.router.navigate(['/verify'], { queryParams: { email: emailaddress, booking: bookingNumber } });
      },
      // Bewust dezelfde melding als bij succes: zo is niet uit te proberen welke e-mailadressen/boekingen bestaan.
      error: () => {
        this.loading.set(false);
        this.notice.set(this.translate.instant('auth.codeSent'));
      },
    });
  }
}
