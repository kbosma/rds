import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatDialogRef, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { DIALOG_FORM_FIELDS } from '../../shared/utils/dialog-form-fields';

@Component({
  selector: 'app-totp-disable-dialog',
  standalone: true,
  providers: [DIALOG_FORM_FIELDS],
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatProgressSpinnerModule,
    TranslatePipe,
  ],
  template: `
    <h2 mat-dialog-title>{{ 'totp.disableTitle' | translate }}</h2>
    <mat-dialog-content>
      <p>{{ 'totp.disablePrompt' | translate }}</p>
      <form [formGroup]="form" (ngSubmit)="onDisable()">
        <mat-form-field class="code-field">
          <mat-label>{{ 'totp.verificationCode' | translate }}</mat-label>
          <input matInput formControlName="totpCode" maxlength="6" inputmode="numeric" autocomplete="one-time-code"
                 placeholder="123456" cdkFocusInitial />
          @if (form.controls.totpCode.touched && form.controls.totpCode.invalid) {
            <mat-error>{{ 'totp.codeInvalid' | translate }}</mat-error>
          } @else {
            <mat-hint>{{ 'totp.codeHint' | translate }}</mat-hint>
          }
        </mat-form-field>
        @if (error()) {
          <p class="error-text">{{ error() | translate }}</p>
        }
      </form>
    </mat-dialog-content>
    <!-- Zelfde knoppenbalk als elke dialoog: annuleren links, de (rode) hoofdactie rechts. -->
    <mat-dialog-actions align="end">
      <button mat-button (click)="dialogRef.close(false)">{{ 'common.cancel' | translate }}</button>
      <button mat-raised-button color="warn" (click)="onDisable()" [disabled]="loading() || form.invalid">
        @if (loading()) {
          <mat-spinner diameter="20"></mat-spinner>
        } @else {
          {{ 'totp.deactivate' | translate }}
        }
      </button>
    </mat-dialog-actions>
  `,
  styles: [`
    .code-field { width: 220px; }
    .code-field input { font-family: monospace; font-size: 18px; letter-spacing: 4px; }
  `],
})
export class TotpDisableDialogComponent {
  dialogRef = inject(MatDialogRef<TotpDisableDialogComponent>);
  private auth = inject(AuthService);
  private fb = inject(FormBuilder);
  private destroyRef = inject(DestroyRef);

  form = this.fb.group({
    totpCode: ['', [Validators.required, Validators.pattern(/^\d{6}$/)]],
  });

  loading = signal(false);
  error = signal('');

  onDisable() {
    if (this.form.invalid || this.loading()) return;
    this.loading.set(true);
    this.error.set('');
    const { totpCode } = this.form.value;
    this.auth.disableTotp(totpCode!).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.loading.set(false);
        this.dialogRef.close(true);
      },
      error: () => {
        this.loading.set(false);
        this.error.set('totp.invalidCode');
      },
    });
  }
}
