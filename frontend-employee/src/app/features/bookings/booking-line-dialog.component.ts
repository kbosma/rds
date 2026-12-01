import { Component, DestroyRef, inject, OnInit, signal, ViewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { forkJoin, map, Observable, of, switchMap } from 'rxjs';
import { AccommodationService } from '../accommodations/accommodation.service';
import { AccommodationSupplierService } from '../accommodations/accommodation-supplier.service';
import { SupplierService } from '../suppliers/supplier.service';
import { BookingLineService } from './booking-line.service';
import { Accommodation, Address, Supplier, AccommodationSupplier, BookingLine } from '../../shared/models';
import { AddressEditorComponent } from '../../shared/components/address-editor.component';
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
      MatButtonToggleModule,
    MatCheckboxModule,
    AddressEditorComponent,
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
            <!-- Eerst kiezen: een accommodatie uit de lijst, of een losse accommodatie voor alleen deze boeking. -->
            <mat-button-toggle-group class="source-toggle" [value]="source()" (change)="setSource($event.value)"
                                     [attr.aria-label]="'bookingLine.source' | translate">
              <mat-button-toggle value="list"><mat-icon>list</mat-icon> {{ 'bookingLine.fromList' | translate }}</mat-button-toggle>
              <mat-button-toggle value="unlisted"><mat-icon>edit_note</mat-icon> {{ 'bookingLine.unlisted' | translate }}</mat-button-toggle>
            </mat-button-toggle-group>

            @if (source() === 'list') {
              <mat-form-field class="full-width">
                <mat-label>{{ 'bookingLine.accommodation' | translate }}</mat-label>
                <mat-select formControlName="accommodationId" (selectionChange)="onAccommodationChange()">
                  @for (acc of accommodations(); track acc.accommodationId) {
                    <mat-option [value]="acc.accommodationId">{{ acc.name }} ({{ acc.key }})</mat-option>
                  }
                </mat-select>
              </mat-form-field>
              <!-- Leverancier: vanzelf bij één gekoppelde leverancier; anders kiezen. -->
              @if (resolvedSuppliers().length > 1 || unlinked()) {
                <mat-form-field class="full-width">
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
              <!-- Losse accommodatie: alleen voor deze boeking, niet in de lijst Accommodaties. -->
              <div class="row">
                <mat-form-field class="flex-2">
                  <mat-label>{{ 'common.name' | translate }}</mat-label>
                  <input matInput formControlName="unlistedName" />
                  @if (form.controls.unlistedName.hasError('required')) {
                    <mat-error>{{ 'common.required' | translate }}</mat-error>
                  }
                </mat-form-field>
                <mat-form-field class="flex-1">
                  <mat-label>{{ 'common.code' | translate }}</mat-label>
                  <input matInput formControlName="unlistedKey" />
                  @if (form.controls.unlistedKey.hasError('required')) {
                    <mat-error>{{ 'bookingLine.codeRequiredForList' | translate }}</mat-error>
                  }
                </mat-form-field>
              </div>
              <app-address-editor [addresses]="unlistedAddresses()" [canManage]="true" defaultRole="accommodatie"
                                  (create)="addUnlistedAddress($event)" (update)="updateUnlistedAddress($event.addressId, $event.payload)"
                                  (remove)="removeUnlistedAddress($event)" />
              <mat-form-field class="full-width supplier-field">
                <mat-label>{{ 'bookingLine.supplierOptional' | translate }}</mat-label>
                <mat-select formControlName="unlistedSupplierId">
                  <mat-option [value]="null">{{ 'bookingLine.noSupplier' | translate }}</mat-option>
                  @for (sup of allSuppliers(); track sup.supplierId) {
                    <mat-option [value]="sup.supplierId">{{ sup.name }}@if (sup.telephone) { · {{ sup.telephone }} }</mat-option>
                  }
                </mat-select>
              </mat-form-field>
              @if (canCreateSupplier) {
                <button mat-button type="button" class="new-supplier-btn" (click)="createSupplier()">
                  <mat-icon>add</mat-icon> {{ 'bookingLine.newSupplier' | translate }}
                </button>
              }
              <!-- Alleen wie accommodaties mag toevoegen, en alleen als die dat zelf aanvinkt. -->
              @if (canCreateAccommodation) {
                <mat-checkbox formControlName="addToList" class="add-to-list">
                  {{ 'bookingLine.addToList' | translate }}
                </mat-checkbox>
                <p class="hint add-to-list-hint">{{ 'bookingLine.addToListHint' | translate }}</p>
              }
            }
          } @else {
            <div class="resolved-field">
              <span class="resolved-label">{{ 'bookingLine.accommodation' | translate }}</span>
              <span class="resolved-value">
                {{ editAccommodationName }}
                @if (!accommodationListed()) {
                  <span class="badge badge-neutral unlisted-badge">{{ 'bookingLine.unlistedBadge' | translate }}</span>
                }
              </span>
            </div>
            @if (!accommodationListed() && canCreateAccommodation) {
              <!-- Later alsnog opnemen in de lijst (met code), door wie accommodaties mag toevoegen. -->
              <div class="list-later row">
                <mat-form-field class="flex-1">
                  <mat-label>{{ 'common.code' | translate }}</mat-label>
                  <input matInput [formControl]="listKey" />
                </mat-form-field>
                <button mat-stroked-button type="button" class="act-create add-to-list-btn" (click)="addExistingToList()"
                        [disabled]="!listKey.value?.trim() || listing()">
                  <mat-icon>playlist_add</mat-icon> {{ 'bookingLine.addToListNow' | translate }}
                </button>
              </div>
            }
            <div class="resolved-field">
              <span class="resolved-label">{{ 'bookingLine.supplier' | translate }}</span>
              <span class="resolved-value">{{ editSupplierName || ('bookingLine.noSupplier' | translate) }}</span>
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
    .source-toggle { display: flex; width: 100%; box-sizing: border-box; margin-bottom: 16px; }
    .source-toggle mat-button-toggle { flex: 1; }
    .supplier-field { margin-top: 8px; }
    .add-to-list { display: block; margin-top: 4px; }
    .add-to-list-hint { margin: 0 0 12px 40px; }
    .unlisted-badge { margin-left: 6px; vertical-align: middle; }
    .list-later { align-items: center; margin: -4px 0 12px; }
    .list-later .add-to-list-btn { margin-bottom: 20px; }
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

  @ViewChild(AddressEditorComponent) private addressEditor?: AddressEditorComponent;

  isEdit = !!this.data.bookingLine;
  /** Uit de lijst of een losse accommodatie (alleen bij aanmaken). */
  source = signal<'list' | 'unlisted'>('list');
  /** Adressen van de losse accommodatie; pas bij opslaan aangemaakt (tijdelijke ids tot dan). */
  unlistedAddresses = signal<Address[]>([]);
  /** Bij bewerken: staat de accommodatie in de lijst? Wordt true na "opnemen in de lijst". */
  accommodationListed = signal(this.data.bookingLine?.accommodationListed !== false);
  /** In deze dialoog in de lijst opgenomen: dan ververst de boeking ook als de dialoog zonder opslaan sluit. */
  readonly addedToList = signal(false);
  listKey = new FormControl('');
  listing = signal(false);
  editAccommodationName = this.data.bookingLine?.accommodationName ?? '';
  editSupplierName = this.data.bookingLine?.supplierName ?? '';

  accommodations = signal<Accommodation[]>([]);
  allSuppliers = signal<Supplier[]>([]);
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
    unlistedName: [''],
    unlistedKey: [''],
    unlistedSupplierId: [null as string | null],
    addToList: [false],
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
    // Opnemen in de lijst vraagt om een code.
    this.form.controls.addToList.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((add) => {
      this.form.controls.unlistedKey.setValidators(add ? Validators.required : null);
      this.form.controls.unlistedKey.updateValueAndValidity();
    });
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

  /** Uit de lijst of los: de verplichte velden wisselen mee. */
  setSource(source: 'list' | 'unlisted') {
    this.source.set(source);
    const f = this.form.controls;
    const unlisted = source === 'unlisted';
    f.accommodationId.setValidators(unlisted ? null : Validators.required);
    f.supplierId.setValidators(unlisted ? null : Validators.required);
    f.unlistedName.setValidators(unlisted ? Validators.required : null);
    [f.accommodationId, f.supplierId, f.unlistedName].forEach((c) => c.updateValueAndValidity());
    this.resetWarnings();
  }

  addUnlistedAddress(payload: Partial<Address>) {
    this.unlistedAddresses.update((list) => [...list, { ...payload, addressId: 'new-' + crypto.randomUUID() } as Address]);
    this.addressEditor?.close();
  }

  updateUnlistedAddress(addressId: string, payload: Partial<Address>) {
    this.unlistedAddresses.update((list) => list.map((a) => (a.addressId === addressId ? { ...a, ...payload } : a)));
    this.addressEditor?.close();
  }

  removeUnlistedAddress(address: Address) {
    this.unlistedAddresses.update((list) => list.filter((a) => a.addressId !== address.addressId));
  }

  /** Bij bewerken: de losse accommodatie van deze regel alsnog in de lijst opnemen (met code). */
  addExistingToList() {
    const key = this.listKey.value?.trim();
    if (!key || this.listing() || !this.data.bookingLine) return;
    this.listing.set(true);
    this.accommodationService.addToList(this.data.bookingLine.accommodationId, key)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => {
          this.listing.set(false);
          this.accommodationListed.set(true);
          this.addedToList.set(true);
          this.snackBar.open(this.translate.instant('bookingLine.addedToList'), this.translate.instant('common.close'), { duration: 3000 });
        },
        error: () => {
          this.listing.set(false);
          this.snackBar.open(this.translate.instant('bookingLine.addToListError'), this.translate.instant('common.close'), { duration: 5000 });
        },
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
            this.form.get(this.source() === 'unlisted' ? 'unlistedSupplierId' : 'supplierId')!.setValue(created.supplierId);
          },
          error: () => this.snackBar.open(this.translate.instant('bookingLine.createError'), this.translate.instant('common.close'), { duration: 5000 }),
        });
      });
  }

  /**
   * Maakt de losse accommodatie aan (met adressen) en neemt haar, als de gebruiker dat aanvinkte, op in de lijst.
   * Geeft het id van de accommodatie.
   */
  private createUnlistedAccommodation(raw: { unlistedName: string | null; unlistedKey: string | null; addToList: boolean | null }): Observable<string> {
    const key = raw.unlistedKey?.trim() || null;
    const addresses = this.unlistedAddresses().map(({ addressId: _tempId, ...address }) => address);
    return this.accommodationService.createUnlisted({ key, name: raw.unlistedName!.trim(), addresses }).pipe(
      switchMap((created) => raw.addToList && this.canCreateAccommodation && key
        ? this.accommodationService.addToList(created.accommodationId, key)
        : of(created)),
      map((accommodation) => accommodation.accommodationId),
    );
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
      : this.source() === 'unlisted'
        ? (raw.unlistedName || '?')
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
      const line$: Observable<BookingLine> = this.source() === 'unlisted'
        ? this.createUnlistedAccommodation(raw).pipe(
            switchMap((accommodationId) => this.bookingLineService.create({
              bookingId: this.data.bookingId,
              accommodationId,
              supplierId: raw.unlistedSupplierId || null,
              fromDate: raw.fromDate!,
              untilDate: raw.untilDate!,
              price: raw.price!,
            })))
        : link$.pipe(switchMap(() => this.bookingLineService.create({
            bookingId: this.data.bookingId,
            accommodationId: raw.accommodationId!,
            supplierId: raw.supplierId!,
            fromDate: raw.fromDate!,
            untilDate: raw.untilDate!,
            price: raw.price!,
          })));
      line$.pipe(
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
