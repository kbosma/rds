import { Component, computed, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { TranslatePipe } from '@ngx-translate/core';
import { dietaryOfCategory } from '../models';

/**
 * Compacte weergave van de dieetwensen van een reiziger: diëten als neutrale badges, allergieën/intoleranties als
 * waarschuwing (met icoon), en een info-icoon met de toelichting als tooltip. Niets ingevuld = niets getoond.
 */
@Component({
  selector: 'app-dietary-badges',
  standalone: true,
  imports: [MatIconModule, MatTooltipModule, TranslatePipe],
  template: `
    @if (allergies().length || diets().length || notes()) {
      <span class="dietary-badges">
        @for (a of allergies(); track a) {
          <span class="badge badge-danger allergy"><mat-icon aria-hidden="true">warning</mat-icon>{{ 'dietary.' + a | translate }}</span>
        }
        @for (d of diets(); track d) {
          <span class="badge badge-neutral diet">{{ 'dietary.' + d | translate }}</span>
        }
        @if (notes()) {
          <mat-icon class="notes-icon" [matTooltip]="notes()!" [attr.aria-label]="'dietary.notes' | translate">info</mat-icon>
        }
      </span>
    }
  `,
  styles: [`
    .dietary-badges { display: inline-flex; flex-wrap: wrap; align-items: center; gap: 4px; }
    .allergy { display: inline-flex; align-items: center; gap: 2px; }
    .allergy mat-icon { width: 13px; height: 13px; font-size: 13px; }
    .notes-icon { width: 16px; height: 16px; font-size: 16px; color: var(--ui-text-muted); cursor: help; }
  `],
})
export class DietaryBadgesComponent {
  readonly requirements = input<string[] | null | undefined>([]);
  readonly notes = input<string | null | undefined>(null);

  protected readonly diets = computed(() => dietaryOfCategory(this.requirements(), 'diet'));
  protected readonly allergies = computed(() => dietaryOfCategory(this.requirements(), 'allergy'));
}
