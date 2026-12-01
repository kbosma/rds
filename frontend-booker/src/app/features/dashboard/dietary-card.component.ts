import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { LanguageService } from '../../core/i18n/language.service';
import { PortalStore } from '../../core/portal/portal.store';
import { PortalDietary, PortalTravelerDietary } from '../../shared/models/portal.models';
import { dietaryOfCategory } from '../../shared/models/dietary';
import { SectionCardComponent } from '../../shared/components/section-card.component';
import { DietaryDialogComponent } from './dietary-dialog.component';

/**
 * Dieetwensen van de reizigers. Per reiziger de keuzes (allergieën als waarschuwing) en een knop om te wijzigen,
 * zolang de termijn loopt; daarna alleen-lezen met een verwijzing naar de organisatie.
 */
@Component({
  selector: 'app-dietary-card',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, MatButtonModule, MatDialogModule, MatIconModule, TranslatePipe, SectionCardComponent],
  template: `
    <app-section-card
      titleKey="dashboard.dietary.title"
      icon="restaurant"
      [status]="store.dietary.status()"
      [empty]="travelers().length === 0"
      emptyKey="dashboard.dietary.empty"
      (retry)="store.reload('dietary')">
      @if (dietary(); as d) {
        <p class="deadline" [class.closed]="!d.changeable">
          <mat-icon aria-hidden="true">{{ d.changeable ? 'event' : 'lock' }}</mat-icon>
          @if (!d.changeable) {
            {{ 'dashboard.dietary.closed' | translate }}
          } @else if (d.lastChangeDate) {
            {{ 'dashboard.dietary.until' | translate: { date: (d.lastChangeDate | date: 'd MMMM y' : undefined : locale()) } }}
          } @else {
            {{ 'dashboard.dietary.open' | translate }}
          }
        </p>
      }
      <ul class="list">
        @for (t of travelers(); track t.travelerId) {
          <li class="row">
            <div class="g">
              <div class="name">{{ t.firstname }}</div>
              @if (t.dietaryRequirements.length || t.dietaryNotes) {
                <div class="badges">
                  @for (a of allergiesOf(t); track a) {
                    <span class="badge allergy"><mat-icon aria-hidden="true">warning</mat-icon>{{ 'dietary.' + a | translate }}</span>
                  }
                  @for (d of dietsOf(t); track d) {
                    <span class="badge diet">{{ 'dietary.' + d | translate }}</span>
                  }
                </div>
                @if (t.dietaryNotes) {
                  <div class="notes">{{ t.dietaryNotes }}</div>
                }
              } @else {
                <div class="none">{{ 'dashboard.dietary.none' | translate }}</div>
              }
            </div>
            @if (dietary()?.changeable) {
              <button mat-stroked-button type="button" class="edit" (click)="edit(t)">
                <mat-icon>edit</mat-icon> {{ 'dashboard.dietary.edit' | translate }}
              </button>
            }
          </li>
        }
      </ul>
    </app-section-card>
  `,
  styles: [`
    :host { display: block; height: 100%; }
    .deadline { display: flex; align-items: flex-start; gap: 6px; margin: 0 0 10px; font-size: .88em; color: var(--ui-text-muted); }
    .deadline.closed { color: var(--ui-text); }
    /* Bij de eerste regel, ook als de tekst op een telefoon over twee regels loopt. */
    .deadline mat-icon { flex: none; width: 18px; height: 18px; font-size: 18px; margin-top: 1px; }
    .list { list-style: none; margin: 0; padding: 0; }
    .row { display: flex; align-items: center; gap: 10px; padding: 9px 0; border-top: 1px solid var(--ui-line); }
    .row:first-child { border-top: 0; }
    .g { flex: 1; min-width: 0; }
    .name { font-weight: 500; }
    .badges { display: flex; flex-wrap: wrap; gap: 4px; margin-top: 4px; }
    .badge { display: inline-flex; align-items: center; gap: 2px; font-size: .74em; padding: 1px 8px; border-radius: 99px; border: 1px solid; }
    .badge mat-icon { width: 13px; height: 13px; font-size: 13px; }
    .allergy { color: #b42318; background: #fdecea; border-color: #f5c2bd; }
    .diet { color: var(--ui-text-muted); background: #f1f5f6; border-color: var(--ui-line); }
    .notes { margin-top: 4px; font-size: .85em; color: var(--ui-text-muted); font-style: italic; overflow-wrap: anywhere; }
    .none { font-size: .88em; color: var(--ui-text-muted); }
    .edit { flex: none; }
  `],
})
export class DietaryCardComponent {
  protected readonly store = inject(PortalStore);
  protected readonly locale = inject(LanguageService).currentLang;
  private readonly dialog = inject(MatDialog);

  protected readonly dietary = computed(() => this.store.dietary.data());
  protected readonly travelers = computed(() => this.dietary()?.travelers ?? []);

  protected dietsOf(t: PortalTravelerDietary): string[] {
    return dietaryOfCategory(t.dietaryRequirements, 'diet');
  }

  protected allergiesOf(t: PortalTravelerDietary): string[] {
    return dietaryOfCategory(t.dietaryRequirements, 'allergy');
  }

  protected edit(traveler: PortalTravelerDietary): void {
    this.dialog.open<DietaryDialogComponent, PortalTravelerDietary, PortalDietary | 'closed'>(DietaryDialogComponent, {
      data: traveler, width: '560px', maxWidth: '95vw', autoFocus: 'dialog',
    }).afterClosed().subscribe((result) => {
      if (result === 'closed') {
        this.store.reload('dietary'); // termijn voorbij: toon de alleen-lezen stand
      } else if (result) {
        this.store.dietary.data.set(result);
      }
    });
  }
}
