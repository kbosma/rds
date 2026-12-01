import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { TranslatePipe } from '@ngx-translate/core';
import { PortalService } from '../../core/portal/portal.service';
import { PortalDietary, PortalTravelerDietary } from '../../shared/models/portal.models';
import { ALLERGIES, DIETARY_NOTES_MAX, dietaryOfCategory, DIETS } from '../../shared/models/dietary';
import { FORM_FIELDS } from '../../shared/form-fields';

/**
 * De boeker wijzigt de dieetwensen van één reiziger. Sluit met de bijgewerkte dieetwensen van alle reizigers (zoals
 * de server ze teruggeeft), met {@code 'closed'} als de termijn intussen voorbij bleek (de kaart ververst dan), of
 * zonder waarde bij annuleren. Bovenaan staat waarvoor we het gebruiken (AVG: het
 * gaat om gezondheidsgegevens; invullen is vrijwillig).
 */
@Component({
  selector: 'app-dietary-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [FORM_FIELDS],
  imports: [
    ReactiveFormsModule, MatDialogModule, MatButtonModule, MatChipsModule, MatFormFieldModule, MatIconModule,
    MatInputModule, MatProgressSpinnerModule, TranslatePipe,
  ],
  template: `
    <h2 mat-dialog-title>{{ 'dashboard.dietary.dialogTitle' | translate: { name: traveler.firstname } }}</h2>
    <mat-dialog-content>
      <p class="privacy">
        <mat-icon aria-hidden="true">shield</mat-icon>
        <span>{{ 'dashboard.dietary.privacy' | translate }}</span>
      </p>
      <form [formGroup]="form">
        <p class="group-label" id="diets-label">{{ 'dietary.diets' | translate }}</p>
        <mat-chip-listbox formControlName="diets" multiple aria-labelledby="diets-label">
          @for (d of diets; track d) {
            <mat-chip-option [value]="d">{{ 'dietary.' + d | translate }}</mat-chip-option>
          }
        </mat-chip-listbox>
        <p class="group-label" id="allergies-label">{{ 'dietary.allergies' | translate }}</p>
        <mat-chip-listbox formControlName="allergies" multiple class="allergy-chips" aria-labelledby="allergies-label">
          @for (a of allergies; track a) {
            <mat-chip-option [value]="a">{{ 'dietary.' + a | translate }}</mat-chip-option>
          }
        </mat-chip-listbox>
        <mat-form-field class="notes-field">
          <mat-label>{{ 'dietary.notes' | translate }}</mat-label>
          <textarea matInput formControlName="dietaryNotes" rows="3" [maxlength]="notesMax"
                    [placeholder]="'dietary.notesPlaceholder' | translate"></textarea>
          <mat-hint align="end">{{ form.controls.dietaryNotes.value.length }} / {{ notesMax }}</mat-hint>
        </mat-form-field>
      </form>
      @if (error() === 'closed') {
        <p class="error" role="alert">{{ 'dashboard.dietary.closed' | translate }}</p>
      } @else if (error()) {
        <p class="error" role="alert">{{ 'dashboard.dietary.saveError' | translate }}</p>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" (click)="cancel()">{{ (error() === 'closed' ? 'common.close' : 'common.cancel') | translate }}</button>
      <button mat-flat-button type="button" class="save" (click)="save()" [disabled]="saving() || form.invalid || error() === 'closed'">
        @if (saving()) {
          <mat-spinner diameter="18"></mat-spinner>
        } @else {
          {{ 'common.save' | translate }}
        }
      </button>
    </mat-dialog-actions>
  `,
  styles: [`
    .privacy {
      display: flex; gap: 8px; align-items: flex-start; margin: 0 0 16px; padding: 10px 12px; border-radius: 8px;
      background: var(--ui-primary-faint); color: var(--ui-text-muted); font-size: .88em;
    }
    .privacy mat-icon { flex: none; width: 18px; height: 18px; font-size: 18px; color: var(--theme-primary); }
    .group-label { margin: 0 0 6px; font-size: .82em; color: var(--ui-text-muted); }
    mat-chip-listbox { display: block; margin-bottom: 14px; }
    /* Gekozen allergie in de waarschuwingskleur. */
    .allergy-chips .mat-mdc-chip-selected {
      --mat-chip-elevated-selected-container-color: color-mix(in srgb, var(--act-delete) 14%, white);
      --mat-chip-selected-label-text-color: var(--act-delete);
      --mat-chip-with-icon-selected-icon-color: var(--act-delete);
    }
    .notes-field { width: 100%; }
    .error { margin: 8px 0 0; color: #c62828; }
  `],
})
export class DietaryDialogComponent {
  private readonly api = inject(PortalService);
  private readonly dialogRef = inject(MatDialogRef<DietaryDialogComponent, PortalDietary | 'closed'>);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);
  protected readonly traveler: PortalTravelerDietary = inject(MAT_DIALOG_DATA);

  protected readonly diets = DIETS;
  protected readonly allergies = ALLERGIES;
  protected readonly notesMax = DIETARY_NOTES_MAX;
  protected readonly saving = signal(false);
  /** 'closed': de server weigert (termijn voorbij; opnieuw proberen helpt niet); 'failed': iets anders ging mis. */
  protected readonly error = signal<'closed' | 'failed' | null>(null);

  readonly form = this.fb.nonNullable.group({
    diets: [dietaryOfCategory(this.traveler.dietaryRequirements, 'diet')],
    allergies: [dietaryOfCategory(this.traveler.dietaryRequirements, 'allergy')],
    dietaryNotes: [this.traveler.dietaryNotes ?? '', Validators.maxLength(DIETARY_NOTES_MAX)],
  });

  /** Sluiten; was de termijn voorbij, dan laat de kaart de nieuwe (alleen-lezen) stand zien. */
  cancel(): void {
    this.dialogRef.close(this.error() === 'closed' ? 'closed' : undefined);
  }

  save(): void {
    if (this.form.invalid || this.saving() || this.error() === 'closed') return;
    this.saving.set(true);
    this.error.set(null);
    const v = this.form.getRawValue();
    this.api.updateDietary(this.traveler.travelerId, {
      dietaryRequirements: [...v.diets, ...v.allergies],
      dietaryNotes: v.dietaryNotes.trim() || null,
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (updated) => this.dialogRef.close(updated),
      error: (err: { status?: number }) => {
        this.saving.set(false);
        this.error.set(err?.status === 400 ? 'closed' : 'failed');
      },
    });
  }
}
