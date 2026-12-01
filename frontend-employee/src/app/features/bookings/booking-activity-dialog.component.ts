import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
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
import { map, Observable, of, switchMap } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ActivityService } from '../activities/activity.service';
import { BookingActivityService } from './booking-activity.service';
import { Activity, BookingActivity } from '../../shared/models';
import { DIALOG_FORM_FIELDS } from '../../shared/utils/dialog-form-fields';

export interface BookingActivityDialogData {
  bookingId: string;
  bookingActivity?: BookingActivity;
}

@Component({
  selector: 'app-booking-activity-dialog',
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
  ],
  template: `
    <h2 mat-dialog-title>{{ isEdit ? ('bookingActivity.editTitle' | translate) : ('bookingActivity.addTitle' | translate) }}</h2>
    <mat-dialog-content>
      @if (loadingData()) {
        <div class="loading"><mat-spinner diameter="30"></mat-spinner></div>
      } @else {
        <form [formGroup]="form">
          @if (!isEdit) {
            <!-- Eerst kiezen: een activiteit uit de lijst, of een losse activiteit voor alleen deze boeking. -->
            <mat-button-toggle-group class="source-toggle" [value]="source()" (change)="setSource($event.value)"
                                     [attr.aria-label]="'bookingActivity.source' | translate">
              <mat-button-toggle value="list"><mat-icon>list</mat-icon> {{ 'bookingActivity.fromList' | translate }}</mat-button-toggle>
              <mat-button-toggle value="unlisted"><mat-icon>edit_note</mat-icon> {{ 'bookingActivity.unlisted' | translate }}</mat-button-toggle>
            </mat-button-toggle-group>

            @if (source() === 'list') {
              <mat-form-field class="full-width">
                <mat-label>{{ 'bookingActivity.activity' | translate }}</mat-label>
                <mat-select formControlName="activityId">
                  @for (act of activities(); track act.activityId) {
                    <mat-option [value]="act.activityId">{{ act.name }} ({{ 'activity.' + act.activityType.toLowerCase() | translate }})</mat-option>
                  }
                </mat-select>
              </mat-form-field>
            } @else {
              <!-- Losse activiteit: alleen voor deze boeking, niet in de lijst Activiteiten. -->
              <div class="row">
                <mat-form-field class="flex-2">
                  <mat-label>{{ 'activity.name' | translate }}</mat-label>
                  <input matInput formControlName="unlistedName" />
                  @if (form.controls.unlistedName.hasError('required')) {
                    <mat-error>{{ 'common.required' | translate }}</mat-error>
                  }
                </mat-form-field>
                <mat-form-field class="flex-1">
                  <mat-label>{{ 'activity.type' | translate }}</mat-label>
                  <mat-select formControlName="unlistedType">
                    @for (t of activityTypes; track t) {
                      <mat-option [value]="t">{{ 'activity.' + t | translate }}</mat-option>
                    }
                  </mat-select>
                  @if (form.controls.unlistedType.hasError('required')) {
                    <mat-error>{{ 'common.required' | translate }}</mat-error>
                  }
                </mat-form-field>
              </div>
              <mat-form-field class="full-width">
                <mat-label>{{ 'activity.description' | translate }}</mat-label>
                <input matInput formControlName="unlistedDescription" maxlength="255" />
              </mat-form-field>
              <!-- Alleen wie activiteiten mag toevoegen, en alleen als die dat zelf aanvinkt. -->
              @if (canCreateActivity) {
                <mat-checkbox formControlName="addToList" class="add-to-list">
                  {{ 'bookingActivity.addToList' | translate }}
                </mat-checkbox>
              }
            }
          } @else {
            <div class="resolved-field">
              <span class="resolved-label">{{ 'bookingActivity.activity' | translate }}</span>
              <span class="resolved-value">
                {{ editActivityName }} ({{ editActivityType }})
                @if (!activityListed()) {
                  <span class="badge badge-neutral unlisted-badge">{{ 'bookingActivity.unlistedBadge' | translate }}</span>
                }
              </span>
              <!-- Later alsnog opnemen in de lijst, door wie activiteiten mag toevoegen. -->
              @if (!activityListed() && canCreateActivity) {
                <button mat-stroked-button type="button" class="act-create add-to-list-btn" (click)="addExistingToList()"
                        [disabled]="listing()">
                  <mat-icon>playlist_add</mat-icon> {{ 'bookingActivity.addToListNow' | translate }}
                </button>
              }
            </div>
          }

          <!-- Wanneer: datum en tijden op één rij; daarna waar en wat het kost. -->
          <div class="row">
            <mat-form-field class="flex-2">
              <mat-label>{{ 'bookingActivity.date' | translate }}</mat-label>
              <input matInput formControlName="activityDate" type="date" />
              @if (form.controls.activityDate.hasError('required')) {
                <mat-error>{{ 'common.required' | translate }}</mat-error>
              }
            </mat-form-field>
            <mat-form-field class="flex-1">
              <mat-label>{{ 'bookingActivity.fromTime' | translate }}</mat-label>
              <input matInput formControlName="fromTime" type="time" />
              @if (form.controls.fromTime.hasError('required')) {
                <mat-error>{{ 'common.required' | translate }}</mat-error>
              }
            </mat-form-field>
            <mat-form-field class="flex-1">
              <mat-label>{{ 'bookingActivity.untilTime' | translate }}</mat-label>
              <input matInput formControlName="untilTime" type="time" />
              @if (form.controls.untilTime.hasError('required')) {
                <mat-error>{{ 'common.required' | translate }}</mat-error>
              } @else if (endsNextDay()) {
                <mat-hint>{{ 'bookingActivity.endsNextDay' | translate }}</mat-hint>
              }
            </mat-form-field>
          </div>

          <div class="row">
            <mat-form-field class="flex-2">
              <mat-label>{{ 'bookingActivity.meetingPoint' | translate }}</mat-label>
              <input matInput formControlName="meetingPoint" />
            </mat-form-field>
            <mat-form-field class="flex-1">
              <mat-label>{{ 'bookingActivity.totalPrice' | translate }}</mat-label>
              <span matTextPrefix>&euro;&nbsp;</span>
              <input matInput type="number" min="0" formControlName="totalPrice" />
            </mat-form-field>
          </div>
        </form>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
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
    </mat-dialog-actions>
  `,
  styles: [`
    .source-toggle { display: flex; width: 100%; box-sizing: border-box; margin-bottom: 16px; }
    .source-toggle mat-button-toggle { flex: 1; }
    .add-to-list { display: block; margin: 0 0 12px; }
    .unlisted-badge { margin-left: 6px; vertical-align: middle; }
    .add-to-list-btn { margin-top: 8px; align-self: flex-start; }
    .resolved-field { display: flex; flex-direction: column; margin-bottom: 16px; }
    .resolved-label { font-size: 12px; color: var(--ui-text-muted); text-transform: uppercase; letter-spacing: 0.5px; }
    .resolved-value { font-size: 15px; font-weight: 500; margin-top: 2px; }
  `],
})
export class BookingActivityDialogComponent implements OnInit {
  private fb = inject(FormBuilder);
  private dialogRef = inject(MatDialogRef<BookingActivityDialogComponent>);
  private data: BookingActivityDialogData = inject(MAT_DIALOG_DATA);
  private snackBar = inject(MatSnackBar);
  private destroyRef = inject(DestroyRef);
  private activityService = inject(ActivityService);
  private bookingActivityService = inject(BookingActivityService);
  private translate = inject(TranslateService);
  private authService = inject(AuthService);

  readonly canCreateActivity = this.authService.hasAuthority('ACTIVITY_CREATE');
  readonly activityTypes = ['tour', 'excursie', 'ticket', 'transfer'];
  /** Uit de lijst of een losse activiteit (alleen bij aanmaken). */
  source = signal<'list' | 'unlisted'>('list');
  /** Bij bewerken: staat de activiteit in de lijst? Wordt true na "opnemen in de lijst". */
  activityListed = signal(this.data.bookingActivity?.activityListed !== false);
  /** In deze dialoog in de lijst opgenomen: dan ververst de boeking ook als de dialoog zonder opslaan sluit. */
  readonly addedToList = signal(false);
  listing = signal(false);

  isEdit = !!this.data.bookingActivity;
  editActivityName = this.data.bookingActivity?.activityName ?? '';
  editActivityType = this.data.bookingActivity?.activityType
    ? this.translate.instant('activity.' + this.data.bookingActivity.activityType.toLowerCase())
    : '';

  activities = signal<Activity[]>([]);
  loadingData = signal(true);
  saving = signal(false);

  form = this.fb.group({
    activityId: [this.data.bookingActivity?.activityId ?? '', Validators.required],
    unlistedName: [''],
    unlistedType: [''],
    unlistedDescription: [''],
    addToList: [false],
    activityDate: [this.data.bookingActivity?.activityDate ?? '', Validators.required],
    fromTime: [this.data.bookingActivity?.fromTime?.substring(0, 5) ?? '', Validators.required],
    untilTime: [this.data.bookingActivity?.untilTime?.substring(0, 5) ?? '', Validators.required],
    meetingPoint: [this.data.bookingActivity?.meetingPoint ?? ''],
    totalPrice: [this.data.bookingActivity?.totalPrice ?? null as number | null, [Validators.min(0)]],
  });

  /** Een tot-tijd vóór de van-tijd betekent dat de activiteit de volgende dag eindigt. */
  endsNextDay(): boolean {
    const { fromTime, untilTime } = this.form.getRawValue();
    return !!fromTime && !!untilTime && untilTime < fromTime;
  }

  ngOnInit() {
    if (this.isEdit) {
      this.loadingData.set(false);
    } else {
      this.activityService.getAll()
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: (activities) => {
            this.activities.set(activities);
            this.loadingData.set(false);
          },
        });
    }
  }

  /** Uit de lijst of los: de verplichte velden wisselen mee. */
  setSource(source: 'list' | 'unlisted') {
    this.source.set(source);
    const f = this.form.controls;
    const unlisted = source === 'unlisted';
    f.activityId.setValidators(unlisted ? null : Validators.required);
    f.unlistedName.setValidators(unlisted ? Validators.required : null);
    f.unlistedType.setValidators(unlisted ? Validators.required : null);
    [f.activityId, f.unlistedName, f.unlistedType].forEach((c) => c.updateValueAndValidity());
  }

  /** Bij bewerken: de losse activiteit van deze regel alsnog in de lijst opnemen. */
  addExistingToList() {
    if (this.listing() || !this.data.bookingActivity) return;
    this.listing.set(true);
    this.activityService.addToList(this.data.bookingActivity.activityId)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => {
          this.listing.set(false);
          this.activityListed.set(true);
          this.addedToList.set(true);
          this.snackBar.open(this.translate.instant('bookingActivity.addedToList'), this.translate.instant('common.close'), { duration: 3000 });
        },
        error: () => {
          this.listing.set(false);
          this.snackBar.open(this.translate.instant('bookingActivity.addToListError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
  }

  /** De gekozen activiteit, of een nieuwe losse (eventueel meteen opgenomen in de lijst). Geeft het id. */
  private resolveActivityId(): Observable<string> {
    const raw = this.form.getRawValue();
    if (this.source() === 'list') {
      return of(raw.activityId!);
    }
    return this.activityService.createUnlisted({
      name: raw.unlistedName!.trim(),
      description: raw.unlistedDescription?.trim() || '',
      activityType: raw.unlistedType!,
    }).pipe(
      switchMap((created) => raw.addToList && this.canCreateActivity
        ? this.activityService.addToList(created.activityId)
        : of(created)),
      map((activity) => activity.activityId),
    );
  }

  onSubmit() {
    if (this.form.invalid || this.saving()) return;
    this.saving.set(true);

    const raw = this.form.getRawValue();

    if (this.isEdit) {
      const ba = this.data.bookingActivity!;
      this.bookingActivityService.update(ba.bookingActivityId, {
        bookingId: ba.bookingId,
        activityId: ba.activityId,
        activityDate: raw.activityDate!,
        fromTime: raw.fromTime!,
        untilTime: raw.untilTime!,
        meetingPoint: raw.meetingPoint!,
        totalPrice: raw.totalPrice!,
      }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => {
          this.saving.set(false);
          this.dialogRef.close(true);
        },
        error: () => {
          this.saving.set(false);
          this.snackBar.open(this.translate.instant('bookingActivity.saveError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
    } else {
      this.resolveActivityId().pipe(
        switchMap((activityId) => this.bookingActivityService.create({
          bookingId: this.data.bookingId,
          activityId,
          activityDate: raw.activityDate!,
          fromTime: raw.fromTime!,
          untilTime: raw.untilTime!,
          meetingPoint: raw.meetingPoint!,
          totalPrice: raw.totalPrice!,
        })),
        takeUntilDestroyed(this.destroyRef),
      ).subscribe({
        next: () => {
          this.saving.set(false);
          this.dialogRef.close(true);
        },
        error: () => {
          this.saving.set(false);
          this.snackBar.open(this.translate.instant('bookingActivity.addError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
    }
  }
}
