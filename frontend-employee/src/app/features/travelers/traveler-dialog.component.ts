import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatSelectModule } from '@angular/material/select';
import { MatChipsModule } from '@angular/material/chips';
import { MatIconModule } from '@angular/material/icon';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { TravelerService } from './traveler.service';
import { ALLERGIES, DIETARY_NOTES_MAX, dietaryOfCategory, DIETS, Traveler } from '../../shared/models';
import { DIALOG_FORM_FIELDS } from '../../shared/utils/dialog-form-fields';

export interface TravelerDialogData {
  bookingId: string;
  traveler?: Traveler;
}

@Component({
  selector: 'app-traveler-dialog',
  standalone: true,
  providers: [DIALOG_FORM_FIELDS],
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatSelectModule,
    MatChipsModule,
    MatIconModule,
    MatDatepickerModule,
    DatePipe,
    MatSnackBarModule,
    TranslatePipe,
  ],
  template: `
    <h2 mat-dialog-title>{{ (isNew() ? 'travelers.addTitle' : 'travelers.editTitle') | translate }}</h2>
    <mat-dialog-content>
      <!-- Zelfde opbouw als de boeker: volledige naam op één rij, daarna de overige persoonsgegevens; dieetwensen als
           eigen sectie (allergieën apart en in een waarschuwingskleur: die kunnen gevaarlijk zijn). -->
      <form [formGroup]="form">
        <section class="form-section">
          <h3 class="form-section-title"><mat-icon>person</mat-icon> {{ 'bookers.sectionPersonal' | translate }}</h3>
          <div class="row">
            <mat-form-field class="flex-2">
              <mat-label>{{ 'travelers.firstname' | translate }}</mat-label>
              <input matInput formControlName="firstname" />
              @if (form.controls.firstname.hasError('required')) {
                <mat-error>{{ 'common.required' | translate }}</mat-error>
              }
            </mat-form-field>
            <mat-form-field class="flex-1">
              <mat-label>{{ 'travelers.prefix' | translate }}</mat-label>
              <input matInput formControlName="prefix" />
            </mat-form-field>
            <mat-form-field class="flex-2">
              <mat-label>{{ 'travelers.lastname' | translate }}</mat-label>
              <input matInput formControlName="lastname" />
              @if (form.controls.lastname.hasError('required')) {
                <mat-error>{{ 'common.required' | translate }}</mat-error>
              }
            </mat-form-field>
          </div>
          <div class="row">
            <mat-form-field class="flex-1">
              <mat-label>{{ 'travelers.initials' | translate }}</mat-label>
              <input matInput formControlName="initials" />
            </mat-form-field>
            <mat-form-field class="flex-1">
              <mat-label>{{ 'travelers.gender' | translate }}</mat-label>
              <mat-select formControlName="gender">
                <mat-option value="man">{{ 'travelers.genderMale' | translate }}</mat-option>
                <mat-option value="vrouw">{{ 'travelers.genderFemale' | translate }}</mat-option>
              </mat-select>
            </mat-form-field>
            <mat-form-field class="flex-1">
              <mat-label>{{ 'common.birthdate' | translate }}</mat-label>
              <input matInput formControlName="birthdate" type="date" />
            </mat-form-field>
          </div>
        </section>

        <section class="form-section dietary">
          <h3 class="form-section-title"><mat-icon>restaurant</mat-icon> {{ 'dietary.sectionTitle' | translate }}</h3>
          <p class="group-label">{{ 'dietary.diets' | translate }}</p>
          <mat-chip-listbox formControlName="diets" multiple class="diet-chips" [attr.aria-label]="'dietary.diets' | translate">
            @for (d of diets; track d) {
              <mat-chip-option [value]="d">{{ 'dietary.' + d | translate }}</mat-chip-option>
            }
          </mat-chip-listbox>
          <p class="group-label">{{ 'dietary.allergies' | translate }}</p>
          <mat-chip-listbox formControlName="allergies" multiple class="allergy-chips" [attr.aria-label]="'dietary.allergies' | translate">
            @for (a of allergies; track a) {
              <mat-chip-option [value]="a">{{ 'dietary.' + a | translate }}</mat-chip-option>
            }
          </mat-chip-listbox>
          <mat-form-field class="full-width notes-field">
            <mat-label>{{ 'dietary.notes' | translate }}</mat-label>
            <textarea matInput formControlName="dietaryNotes" rows="2" [maxlength]="notesMax"
                      [placeholder]="'dietary.notesPlaceholder' | translate"></textarea>
            <mat-hint align="end">{{ form.controls.dietaryNotes.value?.length ?? 0 }} / {{ notesMax }}</mat-hint>
          </mat-form-field>
          @if (data.traveler?.dietaryModifiedBy === 'booker' && data.traveler.dietaryModifiedAt) {
            <p class="modified-by-booker">
              <mat-icon aria-hidden="true">person_edit</mat-icon>
              {{ 'dietary.modifiedByBooker' | translate: { date: (data.traveler.dietaryModifiedAt | date: 'd MMM y, HH:mm') } }}
            </p>
          }
        </section>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'common.cancel' | translate }}</button>
      <button mat-raised-button color="primary" [disabled]="form.invalid || saving()" (click)="save()">
        {{ 'common.save' | translate }}
      </button>
    </mat-dialog-actions>
  `,
  styles: [`
    .group-label { margin: 0 0 6px; font-size: 12px; color: var(--ui-text-muted); }
    mat-chip-listbox { display: block; margin-bottom: 12px; }
    /* Gekozen allergie in de waarschuwingskleur: valt op tussen de diëten. */
    .allergy-chips .mat-mdc-chip-selected {
      --mat-chip-elevated-selected-container-color: color-mix(in srgb, var(--act-delete) 14%, white);
      --mat-chip-selected-label-text-color: var(--act-delete);
      --mat-chip-with-icon-selected-icon-color: var(--act-delete);
    }
    .notes-field { margin-top: 4px; }
    .modified-by-booker { display: flex; align-items: center; gap: 6px; margin: 4px 0 0; font-size: 12.5px; color: var(--ui-text-muted); }
    .modified-by-booker mat-icon { width: 16px; height: 16px; font-size: 16px; }
  `],
})
export class TravelerDialogComponent implements OnInit {
  data = inject<TravelerDialogData>(MAT_DIALOG_DATA);
  private travelerService = inject(TravelerService);
  private dialogRef = inject(MatDialogRef<TravelerDialogComponent>);
  private fb = inject(FormBuilder);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);

  protected readonly diets = DIETS;
  protected readonly allergies = ALLERGIES;
  protected readonly notesMax = DIETARY_NOTES_MAX;

  isNew = signal(true);
  saving = signal(false);

  form = this.fb.group({
    firstname: ['', Validators.required],
    prefix: [''],
    lastname: ['', Validators.required],
    initials: [''],
    gender: [''],
    birthdate: [''],
    diets: [[] as string[]],
    allergies: [[] as string[]],
    dietaryNotes: ['', Validators.maxLength(DIETARY_NOTES_MAX)],
  });

  ngOnInit() {
    if (this.data.traveler) {
      this.isNew.set(false);
      const t = this.data.traveler;
      this.form.patchValue({
        ...t,
        diets: dietaryOfCategory(t.dietaryRequirements, 'diet'),
        allergies: dietaryOfCategory(t.dietaryRequirements, 'allergy'),
        dietaryNotes: t.dietaryNotes ?? '',
      });
    }
  }

  save() {
    if (this.saving()) return;
    this.saving.set(true);
    const v = this.form.value;
    const value: Partial<Traveler> = {
      bookingId: this.data.bookingId,
      firstname: v.firstname ?? undefined,
      prefix: v.prefix ?? undefined,
      lastname: v.lastname ?? undefined,
      initials: v.initials ?? undefined,
      gender: v.gender ?? undefined,
      birthdate: v.birthdate ?? undefined,
      dietaryRequirements: [...(v.diets ?? []), ...(v.allergies ?? [])],
      dietaryNotes: v.dietaryNotes?.trim() || null,
    };
    const op = this.data.traveler
      ? this.travelerService.update(this.data.traveler.travelerId, value)
      : this.travelerService.create(value);
    op.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.snackBar.open(this.translate.instant('travelers.saved'), '', { duration: 3000 });
        this.dialogRef.close(true);
      },
      error: () => {
        this.saving.set(false);
        this.snackBar.open(this.translate.instant('common.saveError'), '', { duration: 3000 });
      },
    });
  }
}
