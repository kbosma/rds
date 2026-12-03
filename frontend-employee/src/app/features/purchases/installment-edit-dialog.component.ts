import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { PurchaseService } from './purchase.service';
import { BookingCost, Installment } from '../../shared/models';
import { DIALOG_FORM_FIELDS } from '../../shared/utils/dialog-form-fields';

export interface InstallmentEditDialogData {
  installment: Installment;
  /** Het laatste termijn is altijd de rest: alleen de datum is aan te passen. */
  isLast: boolean;
}

/** Een termijn aanpassen voor een eenmalige afspraak (§5.2): vervaldatum en, behalve bij het laatste, het bedrag. */
@Component({
  selector: 'app-installment-edit-dialog',
  standalone: true,
  providers: [DIALOG_FORM_FIELDS],
  imports: [
    ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule,
    MatProgressSpinnerModule, MatSnackBarModule, TranslatePipe,
  ],
  template: `
    <h2 mat-dialog-title>{{ 'purchase.editInstallment' | translate }}</h2>
    <mat-dialog-content>
      <p class="hint">{{ 'purchase.editInstallmentHint' | translate }}</p>
      <form [formGroup]="form" class="row">
        <mat-form-field class="flex-1">
          <mat-label>{{ 'purchase.dueDate' | translate }}</mat-label>
          <input matInput type="date" formControlName="dueDate" />
          @if (form.controls.dueDate.hasError('required')) {
            <mat-error>{{ 'common.required' | translate }}</mat-error>
          }
        </mat-form-field>
        <mat-form-field class="flex-1">
          <mat-label>{{ 'common.amount' | translate }}</mat-label>
          <span matTextPrefix>&euro;&nbsp;</span>
          <input matInput type="number" step="0.01" formControlName="amount" />
        </mat-form-field>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'common.cancel' | translate }}</button>
      <button mat-raised-button color="primary" class="save-btn" (click)="save()" [disabled]="saving() || form.invalid">
        @if (saving()) { <mat-spinner diameter="20"></mat-spinner> }
        @else { <ng-container><mat-icon>save</mat-icon> {{ 'common.save' | translate }}</ng-container> }
      </button>
    </mat-dialog-actions>
  `,
  styles: [`.hint { color: var(--ui-text-muted); font-size: 12px; margin: 0 0 12px; }`],
})
export class InstallmentEditDialogComponent {
  readonly data: InstallmentEditDialogData = inject(MAT_DIALOG_DATA);
  private dialogRef = inject(MatDialogRef<InstallmentEditDialogComponent, BookingCost>);
  private fb = inject(FormBuilder);
  private purchaseService = inject(PurchaseService);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);

  saving = signal(false);

  form = this.fb.group({
    dueDate: [this.data.installment.dueDate, Validators.required],
    amount: [{ value: this.data.installment.amount, disabled: this.data.isLast }, Validators.required],
  });

  save() {
    if (this.form.invalid) return;
    this.saving.set(true);
    const v = this.form.getRawValue();
    this.purchaseService.updateInstallment(this.data.installment.bookingCostInstallmentId,
      { dueDate: v.dueDate!, amount: Number(v.amount) })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (cost) => {
          this.saving.set(false);
          this.dialogRef.close(cost);
        },
        error: (err) => {
          this.saving.set(false);
          this.snackBar.open(err?.error?.message ?? this.translate.instant('common.saveError'),
            this.translate.instant('common.close'), { duration: 6000 });
        },
      });
  }
}
