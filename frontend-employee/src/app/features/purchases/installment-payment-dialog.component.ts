import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable, of, switchMap } from 'rxjs';
import { PurchaseService } from './purchase.service';
import { BookingCost, Installment, SUPPLIER_PAYMENT_METHODS, SupplierPaymentMethod } from '../../shared/models';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { DIALOG_FORM_FIELDS } from '../../shared/utils/dialog-form-fields';

export interface InstallmentPaymentDialogData {
  installment: Installment;
}

/**
 * Een termijn handmatig (deels) op betaald zetten (fase 1): bedrag, datum, betaalwijze en eventueel het bewijs. Later
 * (fase 3) doet het bankafschrift dit vanzelf.
 */
@Component({
  selector: 'app-installment-payment-dialog',
  standalone: true,
  providers: [DIALOG_FORM_FIELDS],
  imports: [
    ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule,
    MatIconModule, MatProgressSpinnerModule, MatSnackBarModule, TranslatePipe, MoneyPipe,
  ],
  template: `
    <h2 mat-dialog-title>{{ 'purchase.registerPaymentTitle' | translate }}</h2>
    <mat-dialog-content>
      <p class="hint">{{ 'purchase.amountOpen' | translate: { open: (open | money) } }}</p>
      <form [formGroup]="form">
        <div class="row">
          <mat-form-field class="flex-1">
            <mat-label>{{ 'common.amount' | translate }}</mat-label>
            <span matTextPrefix>&euro;&nbsp;</span>
            <input matInput type="number" step="0.01" formControlName="amount" />
            @if (form.controls.amount.invalid) {
              <mat-error>{{ 'common.required' | translate }}</mat-error>
            }
          </mat-form-field>
          <mat-form-field class="flex-1">
            <mat-label>{{ 'purchase.paymentDate' | translate }}</mat-label>
            <input matInput type="date" formControlName="paymentDate" />
            @if (form.controls.paymentDate.hasError('required')) {
              <mat-error>{{ 'common.required' | translate }}</mat-error>
            }
          </mat-form-field>
        </div>
        <mat-form-field class="full-width">
          <mat-label>{{ 'purchase.paymentMethod' | translate }}</mat-label>
          <mat-select formControlName="paymentMethod">
            @for (pm of paymentMethods; track pm) {
              <mat-option [value]="pm">{{ 'purchase.paymentMethods.' + pm | translate }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
        <mat-form-field class="full-width">
          <mat-label>{{ 'purchase.note' | translate }}</mat-label>
          <input matInput formControlName="note" />
        </mat-form-field>
        <div class="receipt-row">
          <button mat-stroked-button type="button" (click)="fileInput.click()">
            <mat-icon>attach_file</mat-icon> {{ 'purchase.uploadReceipt' | translate }}
          </button>
          <span class="hint">{{ receiptFile()?.name ?? ('purchase.receiptHint' | translate) }}</span>
          <input #fileInput type="file" hidden accept="application/pdf,image/jpeg,image/png,image/webp"
                 (change)="onReceiptSelected($event)" />
        </div>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'common.cancel' | translate }}</button>
      <button mat-raised-button color="primary" class="save-btn" (click)="save()" [disabled]="saving() || form.invalid">
        @if (saving()) { <mat-spinner diameter="20"></mat-spinner> }
        @else { <ng-container><mat-icon>check</mat-icon> {{ 'purchase.registerPayment' | translate }}</ng-container> }
      </button>
    </mat-dialog-actions>
  `,
  styles: [`
    .hint { color: var(--ui-text-muted); font-size: 12px; margin: 0 0 12px; }
    .receipt-row { display: flex; align-items: center; gap: 12px; }
    .receipt-row .hint { margin: 0; }
  `],
})
export class InstallmentPaymentDialogComponent {
  readonly data: InstallmentPaymentDialogData = inject(MAT_DIALOG_DATA);
  private dialogRef = inject(MatDialogRef<InstallmentPaymentDialogComponent, BookingCost>);
  private fb = inject(FormBuilder);
  private purchaseService = inject(PurchaseService);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);

  readonly paymentMethods = SUPPLIER_PAYMENT_METHODS;
  readonly open = round2(this.data.installment.amount - this.data.installment.paidAmount);

  receiptFile = signal<File | null>(null);
  saving = signal(false);

  form = this.fb.group({
    amount: [this.open as number | null, Validators.required],
    paymentDate: [new Date().toISOString().slice(0, 10), Validators.required],
    paymentMethod: ['transfer' as SupplierPaymentMethod],
    note: [''],
  });

  onReceiptSelected(event: Event) {
    this.receiptFile.set((event.target as HTMLInputElement).files?.[0] ?? null);
  }

  save() {
    if (this.form.invalid) return;
    this.saving.set(true);
    const v = this.form.getRawValue();
    this.purchaseService.registerPayment(this.data.installment.bookingCostInstallmentId, {
      amount: Number(v.amount), paymentDate: v.paymentDate!, paymentMethod: v.paymentMethod, note: v.note || null,
    }).pipe(
      switchMap((cost) => this.attachReceipt(cost)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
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

  /** De nieuwste betaling op dit termijn krijgt de gekozen bon. */
  private attachReceipt(cost: BookingCost): Observable<BookingCost> {
    const file = this.receiptFile();
    const installment = cost.installments.find((i) => i.bookingCostInstallmentId === this.data.installment.bookingCostInstallmentId);
    const payment = installment?.payments[installment.payments.length - 1];
    return file && payment ? this.purchaseService.attachReceipt(payment.supplierPaymentId, file) : of(cost);
  }
}

function round2(value: number): number {
  return Math.round(value * 100) / 100;
}
