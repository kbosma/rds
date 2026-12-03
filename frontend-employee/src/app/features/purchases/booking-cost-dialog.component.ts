import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable, of, switchMap } from 'rxjs';
import { SupplierService } from '../suppliers/supplier.service';
import { PurchaseService } from './purchase.service';
import {
  BookingActivity, BookingCost, BookingLine, COST_CATEGORIES, CostCategory, PURCHASE_METHODS, PurchaseMethod,
  SUPPLIER_PAYMENT_METHODS, Supplier, SupplierPaymentMethod,
} from '../../shared/models';
import { DIALOG_FORM_FIELDS } from '../../shared/utils/dialog-form-fields';

export interface BookingCostDialogData {
  bookingId: string;
  lines: BookingLine[];
  activities: BookingActivity[];
  /** Bij wijzigen: de bestaande inkooppost. */
  cost?: BookingCost;
}

/** Waar de post bij hoort: een boekingsregel, een activiteit, of de hele boeking. */
type PartKey = string;
const WHOLE_BOOKING: PartKey = 'booking';

/**
 * Een inkooppost toevoegen of wijzigen (§4.3 voorstel leveranciersbetalingen). Bij toevoegen kies je het onderdeel, de
 * inkoopwijze en de leverancier (uit de lijst of een nieuwe losse leverancier). Bij direct gekocht leg je meteen vast hoe
 * en wanneer er is betaald, en eventueel de bon. Bij wijzigen liggen onderdeel en inkoopwijze vast.
 */
@Component({
  selector: 'app-booking-cost-dialog',
  standalone: true,
  providers: [DIALOG_FORM_FIELDS],
  imports: [
    ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule,
    MatButtonToggleModule, MatIconModule, MatProgressSpinnerModule, MatSnackBarModule, TranslatePipe,
  ],
  template: `
    <h2 mat-dialog-title>{{ (isEdit ? 'purchase.editTitle' : 'purchase.addTitle') | translate }}</h2>
    <mat-dialog-content>
      <form [formGroup]="form">
        @if (!isEdit) {
          <mat-form-field class="full-width">
            <mat-label>{{ 'purchase.part' | translate }}</mat-label>
            <mat-select formControlName="part" (selectionChange)="onPartChange()">
              @for (line of data.lines; track line.bookingLineId) {
                <mat-option [value]="'line:' + line.bookingLineId">{{ line.accommodationName }} · {{ line.fromDate }} – {{ line.untilDate }}</mat-option>
              }
              @for (a of data.activities; track a.bookingActivityId) {
                <mat-option [value]="'activity:' + a.bookingActivityId">{{ a.activityName }} · {{ a.activityDate }}</mat-option>
              }
              <mat-option [value]="wholeBooking">{{ 'purchase.wholeBooking' | translate }}</mat-option>
            </mat-select>
          </mat-form-field>

          <mat-button-toggle-group class="toggle method-toggle" formControlName="purchaseMethod"
                                   [attr.aria-label]="'purchase.method' | translate">
            @for (m of methods; track m) {
              <mat-button-toggle [value]="m">{{ 'purchase.methods.' + m | translate }}</mat-button-toggle>
            }
          </mat-button-toggle-group>
          <p class="hint">{{ 'purchase.methodHints.' + method() | translate }}</p>
        } @else {
          <div class="resolved-field">
            <span class="resolved-label">{{ 'purchase.method' | translate }}</span>
            <span class="resolved-value">{{ 'purchase.methods.' + data.cost!.purchaseMethod | translate }}</span>
          </div>
        }

        <mat-form-field class="full-width">
          <mat-label>{{ 'purchase.description' | translate }}</mat-label>
          <input matInput formControlName="description" />
          @if (form.controls.description.hasError('required')) {
            <mat-error>{{ 'common.required' | translate }}</mat-error>
          }
        </mat-form-field>

        @if (method() !== 'none') {
          <mat-button-toggle-group class="toggle supplier-toggle" [value]="supplierSource()"
                                   (change)="setSupplierSource($event.value)" [attr.aria-label]="'purchase.supplierSource' | translate">
            <mat-button-toggle value="list"><mat-icon>list</mat-icon> {{ 'purchase.fromList' | translate }}</mat-button-toggle>
            <mat-button-toggle value="unlisted"><mat-icon>edit_note</mat-icon> {{ 'purchase.unlisted' | translate }}</mat-button-toggle>
          </mat-button-toggle-group>
          @if (supplierSource() === 'list') {
            <mat-form-field class="full-width">
              <mat-label>{{ 'purchase.supplier' | translate }}</mat-label>
              <mat-select formControlName="supplierId">
                @if (method() === 'direct') {
                  <mat-option [value]="null">—</mat-option>
                }
                @for (s of suppliers(); track s.supplierId) {
                  <mat-option [value]="s.supplierId">{{ s.name }}</mat-option>
                }
              </mat-select>
              @if (form.controls.supplierId.hasError('required')) {
                <mat-error>{{ 'purchase.chooseSupplier' | translate }}</mat-error>
              }
            </mat-form-field>
          } @else {
            <mat-form-field class="full-width">
              <mat-label>{{ 'purchase.newSupplierName' | translate }}</mat-label>
              <input matInput formControlName="newSupplierName" />
              @if (form.controls.newSupplierName.hasError('required')) {
                <mat-error>{{ 'common.required' | translate }}</mat-error>
              }
            </mat-form-field>
          }
        }

        <div class="row">
          <mat-form-field class="flex-1">
            <mat-label>{{ 'purchase.price' | translate }}</mat-label>
            <span matTextPrefix>&euro;&nbsp;</span>
            <input matInput type="number" min="0" step="0.01" formControlName="purchasePrice" />
            <mat-hint>{{ 'purchase.priceHint' | translate }}</mat-hint>
            @if (form.controls.purchasePrice.invalid) {
              <mat-error>{{ 'common.required' | translate }}</mat-error>
            }
          </mat-form-field>
          <mat-form-field class="flex-1">
            <mat-label>{{ 'purchase.category' | translate }}</mat-label>
            <mat-select formControlName="category">
              @if (!isEdit) {
                <mat-option [value]="null">{{ 'purchase.categoryDerived' | translate }}</mat-option>
              }
              @for (c of categories; track c) {
                <mat-option [value]="c">{{ 'purchase.categories.' + c | translate }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
        </div>

        @if (method() === 'on_account') {
          <mat-form-field class="full-width">
            <mat-label>{{ 'purchase.reference' | translate }}</mat-label>
            <input matInput formControlName="supplierReference" />
            <mat-hint>{{ 'purchase.referenceHint' | translate }}</mat-hint>
          </mat-form-field>
        }

        @if (!isEdit && method() === 'direct') {
          <div class="row direct-payment">
            <mat-form-field class="flex-1">
              <mat-label>{{ 'purchase.paymentMethod' | translate }}</mat-label>
              <mat-select formControlName="paymentMethod">
                @for (pm of paymentMethods; track pm) {
                  <mat-option [value]="pm">{{ 'purchase.paymentMethods.' + pm | translate }}</mat-option>
                }
              </mat-select>
            </mat-form-field>
            <mat-form-field class="flex-1">
              <mat-label>{{ 'purchase.paymentDate' | translate }}</mat-label>
              <input matInput type="date" formControlName="paymentDate" />
              @if (form.controls.paymentDate.hasError('required')) {
                <mat-error>{{ 'common.required' | translate }}</mat-error>
              }
            </mat-form-field>
          </div>
          <div class="receipt-row">
            <button mat-stroked-button type="button" (click)="fileInput.click()">
              <mat-icon>attach_file</mat-icon> {{ 'purchase.uploadReceipt' | translate }}
            </button>
            <span class="hint">{{ receiptFile()?.name ?? ('purchase.receiptHint' | translate) }}</span>
            <input #fileInput type="file" hidden accept="application/pdf,image/jpeg,image/png,image/webp"
                   (change)="onReceiptSelected($event)" />
          </div>
        }
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'common.cancel' | translate }}</button>
      <button mat-raised-button color="primary" class="save-btn" (click)="save()" [disabled]="saving() || form.invalid">
        @if (saving()) {
          <mat-spinner diameter="20"></mat-spinner>
        } @else if (isEdit) {
          <ng-container><mat-icon>save</mat-icon> {{ 'common.save' | translate }}</ng-container>
        } @else {
          <ng-container><mat-icon>add</mat-icon> {{ 'common.add' | translate }}</ng-container>
        }
      </button>
    </mat-dialog-actions>
  `,
  styles: [`
    .toggle { display: flex; width: 100%; box-sizing: border-box; margin-bottom: 8px; }
    .toggle mat-button-toggle { flex: 1; }
    .supplier-toggle { margin-top: 4px; margin-bottom: 12px; }
    .hint { color: var(--ui-text-muted); font-size: 12px; margin: 0 0 12px; }
    .receipt-row { display: flex; align-items: center; gap: 12px; margin-bottom: 8px; }
    .receipt-row .hint { margin: 0; }
    .resolved-field { display: flex; flex-direction: column; margin-bottom: 16px; }
    .resolved-label { font-size: 12px; color: var(--ui-text-muted); }
    mat-form-field { margin-bottom: 4px; }
  `],
})
export class BookingCostDialogComponent implements OnInit {
  readonly data: BookingCostDialogData = inject(MAT_DIALOG_DATA);
  private dialogRef = inject(MatDialogRef<BookingCostDialogComponent, BookingCost>);
  private fb = inject(FormBuilder);
  private purchaseService = inject(PurchaseService);
  private supplierService = inject(SupplierService);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);

  readonly isEdit = !!this.data.cost;
  readonly wholeBooking = WHOLE_BOOKING;
  readonly methods = PURCHASE_METHODS;
  readonly categories = COST_CATEGORIES;
  readonly paymentMethods = SUPPLIER_PAYMENT_METHODS;

  suppliers = signal<Supplier[]>([]);
  supplierSource = signal<'list' | 'unlisted'>('list');
  method = signal<PurchaseMethod>(this.data.cost?.purchaseMethod ?? 'on_account');
  receiptFile = signal<File | null>(null);
  saving = signal(false);

  form = this.fb.group({
    part: [this.initialPart() as PartKey],
    purchaseMethod: [this.method() as PurchaseMethod],
    description: [this.data.cost?.description ?? '', [Validators.required, Validators.maxLength(255)]],
    supplierId: [this.data.cost?.supplierId ?? (null as string | null)],
    newSupplierName: [''],
    purchasePrice: [this.data.cost?.purchasePrice ?? (null as number | null), [Validators.required, Validators.min(0)]],
    category: [this.data.cost?.category ?? (null as CostCategory | null)],
    supplierReference: [this.data.cost?.supplierReference ?? ''],
    paymentMethod: ['credit_card' as SupplierPaymentMethod],
    paymentDate: [new Date().toISOString().slice(0, 10)],
  });

  ngOnInit() {
    this.supplierService.getAll().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (list) => {
        const current = this.data.cost;
        // Een losse leverancier staat niet in de lijst; bij wijzigen tonen we hem toch.
        if (current?.supplierId && !list.some((s) => s.supplierId === current.supplierId)) {
          list = [...list, { supplierId: current.supplierId, name: current.supplierName ?? '', key: null } as Supplier];
        }
        this.suppliers.set([...list].sort((a, b) => a.name.localeCompare(b.name)));
      },
      error: () => this.suppliers.set([]),
    });
    this.form.controls.purchaseMethod.valueChanges.pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((m) => this.setMethod(m ?? 'on_account'));
    this.setMethod(this.method());
    if (!this.isEdit) this.onPartChange();
  }

  /** Bij een regel stellen we de leverancier en omschrijving voor uit de regel. */
  onPartChange() {
    const part = this.form.controls.part.value ?? WHOLE_BOOKING;
    if (part.startsWith('line:')) {
      const line = this.data.lines.find((l) => l.bookingLineId === part.slice(5));
      if (line?.supplierId && !this.form.controls.supplierId.value) this.form.controls.supplierId.setValue(line.supplierId);
      if (line && !this.form.controls.description.value) this.form.controls.description.setValue(line.accommodationName);
    } else if (part.startsWith('activity:')) {
      const activity = this.data.activities.find((a) => a.bookingActivityId === part.slice(9));
      if (activity && !this.form.controls.description.value) this.form.controls.description.setValue(activity.activityName);
    }
  }

  setSupplierSource(source: 'list' | 'unlisted') {
    this.supplierSource.set(source);
    this.applyValidators();
  }

  onReceiptSelected(event: Event) {
    const input = event.target as HTMLInputElement;
    this.receiptFile.set(input.files?.[0] ?? null);
  }

  save() {
    if (this.form.invalid) return;
    this.saving.set(true);
    const v = this.form.getRawValue();
    const unlisted = this.supplierSource() === 'unlisted';
    const supplierId = this.method() === 'none' || unlisted ? null : v.supplierId;
    const newSupplierName = this.method() !== 'none' && unlisted ? v.newSupplierName?.trim() || null : null;

    let request: Observable<BookingCost>;
    if (this.isEdit) {
      request = this.purchaseService.update(this.data.cost!.bookingCostId, {
        supplierId, newSupplierName, description: v.description!.trim(), category: v.category!,
        purchasePrice: Number(v.purchasePrice), supplierReference: v.supplierReference || null,
      });
    } else {
      const part = v.part ?? WHOLE_BOOKING;
      request = this.purchaseService.create({
        bookingId: this.data.bookingId,
        bookingLineId: part.startsWith('line:') ? part.slice(5) : null,
        bookingActivityId: part.startsWith('activity:') ? part.slice(9) : null,
        supplierId, newSupplierName,
        description: v.description!.trim(),
        purchaseMethod: this.method(),
        category: v.category,
        purchasePrice: Number(v.purchasePrice),
        supplierReference: this.method() === 'on_account' ? v.supplierReference || null : null,
        directPayment: this.method() === 'direct'
          ? { paymentMethod: v.paymentMethod!, paymentDate: v.paymentDate! } : null,
      }).pipe(switchMap((cost) => this.attachReceipt(cost)));
    }
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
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

  /** Bij direct gekocht: de gekozen bon meteen bij de betaling zetten. */
  private attachReceipt(cost: BookingCost): Observable<BookingCost> {
    const file = this.receiptFile();
    const paymentId = cost.installments[0]?.payments[0]?.supplierPaymentId;
    return file && paymentId ? this.purchaseService.attachReceipt(paymentId, file) : of(cost);
  }

  private setMethod(method: PurchaseMethod) {
    this.method.set(method);
    if (method === 'none') this.form.controls.purchasePrice.setValue(0);
    this.applyValidators();
  }

  /** Op rekening heeft altijd een leverancier; direct gekocht mag zonder. */
  private applyValidators() {
    const { supplierId, newSupplierName, paymentDate } = this.form.controls;
    const unlisted = this.supplierSource() === 'unlisted';
    const needsSupplier = this.method() === 'on_account';
    supplierId.setValidators(needsSupplier && !unlisted ? Validators.required : null);
    newSupplierName.setValidators(unlisted && this.method() !== 'none' ? [Validators.required, Validators.maxLength(255)] : null);
    paymentDate.setValidators(this.method() === 'direct' && !this.isEdit ? Validators.required : null);
    supplierId.updateValueAndValidity({ emitEvent: false });
    newSupplierName.updateValueAndValidity({ emitEvent: false });
    paymentDate.updateValueAndValidity({ emitEvent: false });
  }

  private initialPart(): PartKey {
    const cost = this.data.cost;
    if (cost?.bookingLineId) return 'line:' + cost.bookingLineId;
    if (cost?.bookingActivityId) return 'activity:' + cost.bookingActivityId;
    if (cost) return WHOLE_BOOKING;
    return this.data.lines[0] ? 'line:' + this.data.lines[0].bookingLineId : WHOLE_BOOKING;
  }
}
