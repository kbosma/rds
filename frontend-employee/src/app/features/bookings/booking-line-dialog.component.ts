import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { forkJoin, Observable, of, switchMap } from 'rxjs';
import { AccommodationService } from '../accommodations/accommodation.service';
import { AccommodationSupplierService } from '../accommodations/accommodation-supplier.service';
import { SupplierService } from '../suppliers/supplier.service';
import { BookingLineService } from './booking-line.service';
import { Accommodation, Supplier, AccommodationSupplier, BookingLine } from '../../shared/models';
import { AuthService } from '../../core/auth/auth.service';
import { QuickCreateDialogComponent, QuickCreateResult } from '../../shared/components/quick-create-dialog.component';
import { DIALOG_FORM_FIELDS } from '../../shared/utils/dialog-form-fields';

export interface BookingLineDialogData {
  bookingId: string;
  bookingLine?: BookingLine;
  existingLines: BookingLine[];
}

interface DateWarning {
  type: 'overlap' | 'gap';
  message: string;
}

@Component({
  selector: 'app-booking-line-dialog',
  standalone: true,
  providers: [DIALOG_FORM_FIELDS],
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
    MatProgressSpinnerModule,
    MatSnackBarModule,
    TranslatePipe,
  ],
  template: `
    <h2 mat-dialog-title>{{ isEdit ? ('bookingLine.editTitle' | translate) : ('bookingLine.addTitle' | translate) }}</h2>
    <mat-dialog-content>
      @if (loadingData()) {
        <div class="loading">
          <mat-spinner diameter="30"></mat-spinner>
        </div>
      } @else {
        <form [formGroup]="form">
          @if (!isEdit) {
            <mat-form-field appearance="outline" class="full-width">
              <mat-label>{{ 'bookingLine.accommodation' | translate }}</mat-label>
              <mat-select formControlName="accommodationId" (selectionChange)="onAccommodationChange()">
                @for (acc of accommodations(); track acc.accommodationId) {
                  <mat-option [value]="acc.accommodationId">{{ acc.name }} ({{ acc.key }})</mat-option>
                }
              </mat-select>
            </mat-form-field>
            @if (canCreateAccommodation) {
              <button mat-button type="button" class="new-accommodation-btn" (click)="createAccommodation()">
                <mat-icon>add</mat-icon> {{ 'bookingLine.newAccommodation' | translate }}
              </button>
            }

            <!-- Supplier: auto-resolved, only show select when multiple or when none is linked yet -->
            @if (resolvedSuppliers().length > 1 || unlinked()) {
              <mat-form-field appearance="outline" class="full-width">
                <mat-label>{{ 'bookingLine.supplier' | translate }}</mat-label>
                <mat-select formControlName="supplierId">
                  @for (sup of resolvedSuppliers(); track sup.supplierId) {
                    <mat-option [value]="sup.supplierId">{{ sup.name }}</mat-option>
                  }
                </mat-select>
              </mat-form-field>
              @if (unlinked()) {
                <p class="hint">{{ 'bookingLine.noSupplierLinked' | translate }}</p>
                @if (canCreateSupplier) {
                  <button mat-button type="button" class="new-supplier-btn" (click)="createSupplier()">
                    <mat-icon>add</mat-icon> {{ 'bookingLine.newSupplier' | translate }}
                  </button>
                }
              }
            } @else if (resolvedSupplierName()) {
              <div class="resolved-field">
                <span class="resolved-label">{{ 'bookingLine.supplier' | translate }}</span>
                <span class="resolved-value">{{ resolvedSupplierName() }}</span>
              </div>
            }
          } @else {
            <div class="resolved-field">
              <span class="resolved-label">{{ 'bookingLine.accommodation' | translate }}</span>
              <span class="resolved-value">{{ editAccommodationName }}</span>
            </div>
            <div class="resolved-field">
              <span class="resolved-label">{{ 'bookingLine.supplier' | translate }}</span>
              <span class="resolved-value">{{ editSupplierName }}</span>
            </div>
          }

          <div class="row">
            <mat-form-field appearance="outline" class="flex-1">
              <mat-label>{{ 'bookingLine.fromDate' | translate }}</mat-label>
              <input matInput formControlName="fromDate" type="date" />
              @if (form.controls.fromDate.hasError('required')) {
                <mat-error>{{ 'common.required' | translate }}</mat-error>
              }
            </mat-form-field>
            <mat-form-field appearance="outline" class="flex-1">
              <mat-label>{{ 'bookingLine.untilDate' | translate }}</mat-label>
              <input matInput formControlName="untilDate" type="date" />
              @if (form.controls.untilDate.hasError('required')) {
                <mat-error>{{ 'common.required' | translate }}</mat-error>
              }
            </mat-form-field>
          </div>

          <mat-form-field appearance="outline" class="full-width">
            <mat-label>{{ 'common.price' | translate }}</mat-label>
            <span matTextPrefix>&euro;&nbsp;</span>
            <input matInput type="number" min="0" formControlName="price" />
            @if (form.controls.price.hasError('required')) {
              <mat-error>{{ 'common.required' | translate }}</mat-error>
            }
          </mat-form-field>
        </form>

        @if (warnings().length > 0) {
          <div class="warnings-panel">
            <div class="warnings-title">
              <mat-icon class="warning-icon">warning</mat-icon>
              {{ 'bookingLine.dateWarningTitle' | translate }}
            </div>
            @for (w of warnings(); track w.message) {
              <div class="warning-item">
                <mat-icon class="warning-icon-small">{{ w.type === 'overlap' ? 'event_busy' : 'event_available' }}</mat-icon>
                {{ w.message }}
              </div>
            }
          </div>
        }
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      @if (warnings().length > 0 && warningsShown()) {
        <button mat-button (click)="resetWarnings()">
          <mat-icon>edit_calendar</mat-icon> {{ 'bookingLine.adjustDates' | translate }}
        </button>
        <button mat-raised-button color="warn"
                (click)="onSubmit()"
                [disabled]="saving() || form.invalid || loadingData()">
          @if (saving()) {
            <mat-spinner diameter="20"></mat-spinner>
          } @else {
            <ng-container><mat-icon>save</mat-icon> {{ 'bookingLine.saveAnyway' | translate }}</ng-container>
          }
        </button>
      } @else {
        <button mat-button mat-dialog-close>{{ 'common.cancel' | translate }}</button>
        <button mat-raised-button color="primary"
                (click)="onSubmit()"
                [disabled]="saving() || form.invalid || loadingData()">
          @if (saving()) {
            <mat-spinner diameter="20"></mat-spinner>
          } @else {
            @if (isEdit) {
              <mat-icon>save</mat-icon> {{ 'common.save' | translate }}
            } @else {
              <mat-icon>add</mat-icon> {{ 'common.add' | translate }}
            }
          }
        </button>
      }
    </mat-dialog-actions>
  `,
  styles: [`
    .hint { font-size: 13px; color: var(--ui-text-muted); margin: 0 0 8px; }
    .resolved-field {
      display: flex;
      flex-direction: column;
      margin-bottom: 16px;
    }
    .resolved-label {
      font-size: 12px;
      color: var(--ui-text-muted);
      text-transform: uppercase;
      letter-spacing: 0.5px;
    }
    .resolved-value {
      font-size: 15px;
      font-weight: 500;
      margin-top: 2px;
    }
    .warnings-panel {
      background: #fff3e0;
      border: 1px solid #ffb74d;
      border-radius: 8px;
      padding: 12px 16px;
      margin-top: 8px;
    }
    .warnings-title {
      display: flex;
      align-items: center;
      gap: 8px;
      font-weight: 500;
      color: #e65100;
      margin-bottom: 8px;
    }
    .warning-icon {
      color: #e65100;
    }
    .warning-item {
      display: flex;
      align-items: center;
      gap: 8px;
      font-size: 13px;
      color: #bf360c;
      padding: 4px 0;
    }
    .warning-icon-small {
      font-size: 18px;
      width: 18px;
      height: 18px;
      color: #e65100;
    }
  `],
})
export class BookingLineDialogComponent implements OnInit {
  private fb = inject(FormBuilder);
  private dialogRef = inject(MatDialogRef<BookingLineDialogComponent>);
  private data: BookingLineDialogData = inject(MAT_DIALOG_DATA);
  private snackBar = inject(MatSnackBar);
  private destroyRef = inject(DestroyRef);
  private accommodationService = inject(AccommodationService);
  private supplierService = inject(SupplierService);
  private accommodationSupplierService = inject(AccommodationSupplierService);
  private bookingLineService = inject(BookingLineService);
  private translate = inject(TranslateService);
  private dialog = inject(MatDialog);
  private authService = inject(AuthService);

  readonly canCreateAccommodation = this.authService.hasAuthority('ACCOMMODATION_CREATE');
  readonly canCreateSupplier = this.authService.hasAuthority('SUPPLIER_CREATE');

  isEdit = !!this.data.bookingLine;
  editAccommodationName = this.data.bookingLine?.accommodationName ?? '';
  editSupplierName = this.data.bookingLine?.supplierName ?? '';

  accommodations = signal<Accommodation[]>([]);
  private allSuppliers = signal<Supplier[]>([]);
  private accSupplierLinks = signal<AccommodationSupplier[]>([]);
  resolvedSuppliers = signal<Supplier[]>([]);
  resolvedSupplierName = signal<string | null>(null);
  /** De gekozen accommodatie heeft nog geen leverancier: de gebruiker kiest of maakt er een, en de koppeling volgt bij opslaan. */
  unlinked = signal(false);
  loadingData = signal(true);
  saving = signal(false);
  warnings = signal<DateWarning[]>([]);
  warningsShown = signal(false);

  form = this.fb.group({
    accommodationId: [this.data.bookingLine?.accommodationId ?? '', Validators.required],
    supplierId: [this.data.bookingLine?.supplierId ?? '', Validators.required],
    fromDate: [this.data.bookingLine?.fromDate ?? '', Validators.required],
    untilDate: [this.data.bookingLine?.untilDate ?? '', Validators.required],
    price: [this.data.bookingLine?.price ?? null as number | null, [Validators.required, Validators.min(0)]],
  });

  ngOnInit() {
    if (this.isEdit) {
      this.loadingData.set(false);
    } else {
      this.loadReferenceData();
    }

    this.form.get('fromDate')!.valueChanges.subscribe(() => this.resetWarnings());
    this.form.get('untilDate')!.valueChanges.subscribe(() => this.resetWarnings());
  }

  private loadReferenceData() {
    forkJoin({
      accommodations: this.accommodationService.getAll(),
      suppliers: this.supplierService.getAll(),
      links: this.accommodationSupplierService.getAll(),
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ accommodations, suppliers, links }) => {
        this.accommodations.set(accommodations);
        this.allSuppliers.set(suppliers);
        this.accSupplierLinks.set(links);
        this.loadingData.set(false);
      },
    });
  }

  onAccommodationChange() {
    const accId = this.form.get('accommodationId')!.value;
    this.form.get('supplierId')!.setValue('');
    this.resolvedSuppliers.set([]);
    this.resolvedSupplierName.set(null);
    this.unlinked.set(false);

    if (!accId) return;

    const linkedSupplierIds = this.accSupplierLinks()
      .filter(link => link.accommodationId === accId)
      .map(link => link.supplierId);

    const matched = this.allSuppliers().filter(s => linkedSupplierIds.includes(s.supplierId));

    if (matched.length === 1) {
      this.form.get('supplierId')!.setValue(matched[0].supplierId);
      this.resolvedSupplierName.set(matched[0].name);
      this.resolvedSuppliers.set([]);
    } else if (matched.length > 1) {
      this.resolvedSuppliers.set(matched);
      this.resolvedSupplierName.set(null);
    } else {
      this.unlinked.set(true);
      this.resolvedSuppliers.set(this.allSuppliers());
    }
  }

  /** Maakt een accommodatie aan vanuit de keuzelijst en kiest die meteen. */
  createAccommodation() {
    this.dialog.open(QuickCreateDialogComponent, { width: '420px', data: { titleKey: 'accommodations.newTitle' } })
      .afterClosed().pipe(takeUntilDestroyed(this.destroyRef)).subscribe((result?: QuickCreateResult) => {
        if (!result) return;
        this.accommodationService.create(result).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
          next: (created) => {
            this.accommodations.update(list => [...list, created]);
            this.form.get('accommodationId')!.setValue(created.accommodationId);
            this.onAccommodationChange();
          },
          error: () => this.snackBar.open(this.translate.instant('bookingLine.createError'), this.translate.instant('common.close'), { duration: 5000 }),
        });
      });
  }

  /** Maakt een leverancier aan vanuit de keuzelijst en kiest die meteen voor de gekozen accommodatie. */
  createSupplier() {
    this.dialog.open(QuickCreateDialogComponent, { width: '420px', data: { titleKey: 'suppliers.newTitle' } })
      .afterClosed().pipe(takeUntilDestroyed(this.destroyRef)).subscribe((result?: QuickCreateResult) => {
        if (!result) return;
        this.supplierService.create(result).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
          next: (created) => {
            this.allSuppliers.update(list => [...list, created]);
            this.resolvedSuppliers.update(list => [...list, created]);
            this.form.get('supplierId')!.setValue(created.supplierId);
          },
          error: () => this.snackBar.open(this.translate.instant('bookingLine.createError'), this.translate.instant('common.close'), { duration: 5000 }),
        });
      });
  }

  resetWarnings() {
    this.warnings.set([]);
    this.warningsShown.set(false);
  }

  private analyzeDateWarnings(): DateWarning[] {
    const raw = this.form.getRawValue();
    if (!raw.fromDate || !raw.untilDate) return [];

    const currentLineId = this.data.bookingLine?.bookingLineId;
    const otherLines = (this.data.existingLines ?? [])
      .filter(l => l.bookingLineId !== currentLineId)
      .filter(l => l.fromDate && l.untilDate);

    const currentAccName = this.isEdit
      ? this.editAccommodationName
      : (this.accommodations().find(a => a.accommodationId === raw.accommodationId)?.name ?? '?');

    const allLines = [
      ...otherLines.map(l => ({
        name: l.accommodationName,
        fromDate: l.fromDate,
        untilDate: l.untilDate,
      })),
      {
        name: currentAccName,
        fromDate: raw.fromDate,
        untilDate: raw.untilDate,
      },
    ].sort((a, b) => a.fromDate.localeCompare(b.fromDate));

    const warnings: DateWarning[] = [];

    for (let i = 0; i < allLines.length - 1; i++) {
      const current = allLines[i];
      const next = allLines[i + 1];

      if (current.untilDate > next.fromDate) {
        warnings.push({
          type: 'overlap',
          message: this.translate.instant('bookingLine.overlapWarning', {
            name1: current.name,
            name2: next.name,
          }),
        });
      } else if (current.untilDate < next.fromDate) {
        warnings.push({
          type: 'gap',
          message: this.translate.instant('bookingLine.gapWarning', {
            from: this.formatDate(current.untilDate),
            until: this.formatDate(next.fromDate),
          }),
        });
      }
    }

    return warnings;
  }

  private formatDate(dateStr: string): string {
    const [y, m, d] = dateStr.split('-');
    return `${d}-${m}-${y}`;
  }

  onSubmit() {
    if (this.form.invalid || this.saving()) return;

    // Check warnings before saving
    if (!this.warningsShown()) {
      const detected = this.analyzeDateWarnings();
      if (detected.length > 0) {
        this.warnings.set(detected);
        this.warningsShown.set(true);
        return;
      }
    }

    this.saving.set(true);

    const raw = this.form.getRawValue();

    if (this.isEdit) {
      const bl = this.data.bookingLine!;
      this.bookingLineService.update(bl.bookingLineId, {
        bookingId: bl.bookingId,
        accommodationId: bl.accommodationId,
        supplierId: bl.supplierId,
        fromDate: raw.fromDate!,
        untilDate: raw.untilDate!,
        price: raw.price!,
      }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => {
          this.saving.set(false);
          this.dialogRef.close(true);
        },
        error: () => {
          this.saving.set(false);
          this.snackBar.open(this.translate.instant('bookingLine.saveError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
    } else {
      // Een accommodatie zonder gekoppelde leverancier: leg de koppeling vast, zodat de leverancier de volgende keer vanzelf volgt.
      const link$: Observable<unknown> = this.unlinked() && this.authService.hasAuthority('ACCOMMODATION_CREATE')
        ? this.accommodationSupplierService.create({ accommodationId: raw.accommodationId!, supplierId: raw.supplierId! })
        : of(null);
      link$.pipe(
        switchMap(() => this.bookingLineService.create({
          bookingId: this.data.bookingId,
          accommodationId: raw.accommodationId!,
          supplierId: raw.supplierId!,
          fromDate: raw.fromDate!,
          untilDate: raw.untilDate!,
          price: raw.price!,
        })),
        takeUntilDestroyed(this.destroyRef),
      ).subscribe({
        next: () => {
          this.saving.set(false);
          this.dialogRef.close(true);
        },
        error: () => {
          this.saving.set(false);
          this.snackBar.open(this.translate.instant('bookingLine.addError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
    }
  }
}
