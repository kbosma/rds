import { Component, inject, OnInit, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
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
  selector: 'app-verify-otp',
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
    <app-login-shell [instruction]="'auth.verifyInstruction' | translate" [error]="error()">
      <!-- Naar welk adres de code ging: zo zie je een tikfout meteen en kun je terug om hem te verbeteren. -->
      <p class="sent-to">
        {{ 'auth.sentTo' | translate }} <strong class="sent-to-email">{{ emailaddress }}</strong>
      </p>
      <form [formGroup]="form" (ngSubmit)="onVerify()">
        <mat-form-field class="full-width">
          <mat-label>{{ 'auth.verificationCode' | translate }}</mat-label>
          <mat-icon matPrefix>lock</mat-icon>
          <input matInput formControlName="code" maxlength="6" inputmode="numeric" autocomplete="one-time-code"
                 placeholder="123456" class="code-input" />
          @if (form.controls.code.touched && form.controls.code.invalid) {
            <mat-error>{{ 'auth.codeInvalidFormat' | translate }}</mat-error>
          }
        </mat-form-field>
        <button mat-raised-button color="primary" type="submit" class="full-width submit-btn"
                [disabled]="loading() || form.invalid">
          @if (loading()) {
            <mat-spinner diameter="20"></mat-spinner>
          } @else {
            <ng-container><mat-icon>verified</mat-icon> {{ 'auth.verify' | translate }}</ng-container>
          }
        </button>
        <button mat-button type="button" class="full-width back-btn" (click)="goBack()">
          <mat-icon>arrow_back</mat-icon> {{ 'auth.otherEmail' | translate }}
        </button>
      </form>
    </app-login-shell>
  `,
  styles: [`
    .full-width { width: 100%; }
    .sent-to { margin: -8px 0 20px; text-align: center; font-size: 14px; color: var(--ui-text-muted); }
    .sent-to strong { color: var(--ui-text); overflow-wrap: anywhere; }
    .code-input { font-size: 24px; letter-spacing: 8px; text-align: center; }
    .submit-btn { height: 48px; margin-top: 16px; font-size: 14px; font-weight: 500; letter-spacing: 0.5px; }
    .back-btn { margin-top: 8px; }
  `],
})
export class VerifyOtpComponent implements OnInit {
  private authService = inject(BookerAuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private translate = inject(TranslateService);
  private fb = inject(FormBuilder);

  emailaddress = '';
  bookingNumber = '';
  form = this.fb.nonNullable.group({
    code: ['', [Validators.required, Validators.pattern(/^\d{6}$/)]],
  });
  loading = signal(false);
  error = signal('');

  ngOnInit() {
    this.emailaddress = this.route.snapshot.queryParamMap.get('email') ?? '';
    this.bookingNumber = this.route.snapshot.queryParamMap.get('booking') ?? '';
    if (!this.emailaddress || !this.bookingNumber) {
      this.router.navigate(['/login']);
    }
  }

  onVerify() {
    if (this.form.invalid || this.loading()) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading.set(true);
    this.error.set('');
    this.authService.verifyOtp(this.emailaddress, this.bookingNumber, this.form.controls.code.value).subscribe({
      next: () => {
        this.loading.set(false);
        this.router.navigate(['/dashboard']);
      },
      error: () => {
        this.loading.set(false);
        this.error.set(this.translate.instant('auth.invalidCode'));
      },
    });
  }

  goBack() {
    this.router.navigate(['/login']);
  }
}
