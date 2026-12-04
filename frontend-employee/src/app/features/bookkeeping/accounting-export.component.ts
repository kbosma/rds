import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { RowActionsComponent } from '../../shared/components/row-actions.component';
import { AccountingExport, AccountingExportPreview } from '../../shared/models';
import { BookkeepingService } from './bookkeeping.service';

/**
 * Export naar de boekhouding (§13.4): één zip met CSV-bestanden en de pdf's van facturen en bonnen. Elke export bevat
 * alleen wat nieuw is; wat na een eerdere export is gewijzigd gaat opnieuw mee, gemarkeerd als correctie.
 */
@Component({
  selector: 'app-accounting-export',
  standalone: true,
  imports: [
    DatePipe, ReactiveFormsModule, MatCardModule, MatTableModule, MatFormFieldModule, MatInputModule, MatButtonModule,
    MatIconModule, MatProgressSpinnerModule, MatSnackBarModule, MatTooltipModule, TranslatePipe, RowActionsComponent,
  ],
  template: `
    <div class="page-header">
      <h1>{{ 'exports.title' | translate }}</h1>
    </div>
    <p class="intro">{{ 'exports.intro' | translate }}</p>

    @if (canCreate()) {
      <mat-card class="detail-card new-export-card">
        <mat-card-header><mat-card-title>{{ 'exports.newTitle' | translate }}</mat-card-title></mat-card-header>
        <mat-card-content>
          <form [formGroup]="form" (ngSubmit)="loadPreview()" class="period-form">
            <mat-form-field appearance="outline">
              <mat-label>{{ 'reports.from' | translate }}</mat-label>
              <input matInput type="date" formControlName="from" class="period-from" />
            </mat-form-field>
            <mat-form-field appearance="outline">
              <mat-label>{{ 'reports.until' | translate }}</mat-label>
              <input matInput type="date" formControlName="until" class="period-until" />
            </mat-form-field>
            <button mat-stroked-button type="submit" class="preview-btn" [disabled]="form.invalid || busy()">
              <mat-icon>visibility</mat-icon> {{ 'exports.check' | translate }}
            </button>
          </form>

          @if (preview(); as p) {
            <table class="simple-table preview-table">
              <thead><tr>
                <th>{{ 'exports.part' | translate }}</th>
                <th class="cell-num">{{ 'exports.new' | translate }}</th>
                <th class="cell-num">{{ 'exports.corrections' | translate }}</th>
              </tr></thead>
              <tbody>
                @for (part of p.parts; track part.type) {
                  <tr class="part-row">
                    <td>{{ 'exports.parts.' + part.type | translate }}</td>
                    <td class="cell-num">{{ part.newCount }}</td>
                    <td class="cell-num">{{ part.correctionCount }}</td>
                  </tr>
                }
              </tbody>
            </table>
            @if (p.itemCount === 0) {
              <p class="banner nothing-new">{{ 'exports.nothingNew' | translate }}</p>
            } @else if (p.correctionCount > 0) {
              <p class="hint">{{ 'exports.correctionHint' | translate }}</p>
            }
            <div class="actions">
              <span></span>
              <button mat-raised-button color="primary" class="create-btn" (click)="create()" [disabled]="busy() || p.itemCount === 0 || !previewMatchesForm()">
                <mat-icon>archive</mat-icon> {{ 'exports.create' | translate }}
              </button>
            </div>
          }
        </mat-card-content>
      </mat-card>
    }

    <h2>{{ 'exports.earlier' | translate }}</h2>
    @if (loading()) {
      <div class="loading"><mat-spinner diameter="40"></mat-spinner></div>
    } @else {
      <div class="table-container section-card">
        <table mat-table [dataSource]="exports()" class="full-width export-table">
          <ng-container matColumnDef="createdAt">
            <th mat-header-cell *matHeaderCellDef>{{ 'exports.createdAt' | translate }}</th>
            <td mat-cell *matCellDef="let e" class="cell-nowrap">{{ e.createdAt | date:'dd-MM-yyyy HH:mm' }}</td>
          </ng-container>
          <ng-container matColumnDef="period">
            <th mat-header-cell *matHeaderCellDef>{{ 'exports.period' | translate }}</th>
            <td mat-cell *matCellDef="let e" class="cell-nowrap">{{ e.periodFrom | date:'dd-MM-yyyy' }} – {{ e.periodUntil | date:'dd-MM-yyyy' }}</td>
          </ng-container>
          <ng-container matColumnDef="items">
            <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'exports.items' | translate }}</th>
            <td mat-cell *matCellDef="let e" class="cell-num">{{ e.itemCount }}</td>
          </ng-container>
          <ng-container matColumnDef="corrections">
            <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'exports.corrections' | translate }}</th>
            <td mat-cell *matCellDef="let e" class="cell-num">{{ e.correctionCount }}</td>
          </ng-container>
          <ng-container matColumnDef="by">
            <th mat-header-cell *matHeaderCellDef>{{ 'exports.by' | translate }}</th>
            <td mat-cell *matCellDef="let e">{{ e.createdByName ?? '—' }}</td>
          </ng-container>
          <ng-container matColumnDef="actions" stickyEnd>
            <th mat-header-cell *matHeaderCellDef class="actions-header">{{ 'common.actions' | translate }}</th>
            <td mat-cell *matCellDef="let e" class="actions-cell">
              <app-row-actions>
                <button type="button" mat-icon-button class="download-btn act-info" (click)="download(e)" [disabled]="busy()"
                        [matTooltip]="'exports.download' | translate" [attr.aria-label]="'exports.download' | translate">
                  <mat-icon>download</mat-icon>
                </button>
              </app-row-actions>
            </td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="columns"></tr>
          <tr mat-row *matRowDef="let row; columns: columns" class="export-row"></tr>
          <tr class="mat-row" *matNoDataRow><td class="mat-cell no-exports" [attr.colspan]="columns.length">{{ 'exports.none' | translate }}</td></tr>
        </table>
      </div>
    }
  `,
  styles: [`
    .intro, .hint { color: var(--ui-text-muted); }
    .period-form { display: flex; flex-wrap: wrap; gap: 12px; align-items: baseline; }
    .simple-table { border-collapse: collapse; font-size: 14px; min-width: 420px; margin: 8px 0 12px; }
    .simple-table th, .simple-table td { padding: 6px 12px; border-bottom: 1px solid #e0e0e0; text-align: left; }
    .simple-table .cell-num { text-align: right; }
    .simple-table tbody tr:nth-child(even) { background: var(--ui-primary-faint, #fafafa); }
    h2 { margin-top: 24px; }
  `],
})
export class AccountingExportComponent implements OnInit {
  private service = inject(BookkeepingService);
  private auth = inject(AuthService);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);
  private fb = inject(FormBuilder);

  readonly columns = ['createdAt', 'period', 'items', 'corrections', 'by', 'actions'];
  form = this.fb.nonNullable.group({ from: ['', Validators.required], until: ['', Validators.required] });
  exports = signal<AccountingExport[]>([]);
  preview = signal<AccountingExportPreview | null>(null);
  loading = signal(true);
  busy = signal(false);
  canCreate = computed(() => this.auth.can({ anyOf: ['ACCOUNTING_EXPORT_CREATE'] }));
  private formValue = signal(this.form.getRawValue());
  /** De knop "maken" hoort bij de getoonde aantallen: na een andere periode eerst opnieuw controleren. */
  previewMatchesForm = computed(() => {
    const p = this.preview();
    const v = this.formValue();
    return !!p && p.periodFrom === v.from && p.periodUntil === v.until;
  });

  ngOnInit() {
    this.form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.formValue.set(this.form.getRawValue()));
    this.loadExports();
    if (this.canCreate()) {
      // Zonder periode stelt de server voor: na de vorige export tot het einde van de vorige maand.
      this.service.preview().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (p) => {
          this.form.setValue({ from: p.periodFrom, until: p.periodUntil });
          this.preview.set(p);
        },
        error: (err) => this.fail(err),
      });
    }
  }

  loadPreview() {
    if (this.form.invalid) return;
    const { from, until } = this.form.getRawValue();
    this.busy.set(true);
    this.service.preview(from, until).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (p) => {
        this.preview.set(p);
        this.busy.set(false);
      },
      error: (err) => this.fail(err),
    });
  }

  create() {
    const { from, until } = this.form.getRawValue();
    this.busy.set(true);
    this.service.createExport(from, until).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (created) => {
        this.snackBar.open(this.translate.instant('exports.created', { count: created.itemCount }),
          this.translate.instant('common.close'), { duration: 4000 });
        this.busy.set(false);
        this.download(created);
        this.loadExports();
        this.loadPreview();
      },
      error: (err) => this.fail(err),
    });
  }

  download(e: AccountingExport) {
    this.busy.set(true);
    this.service.download(e.accountingExportId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (response) => {
        const disposition = response.headers.get('Content-Disposition') ?? '';
        const name = /filename="?([^";]+)"?/.exec(disposition)?.[1] ?? e.fileName;
        const url = URL.createObjectURL(response.body!);
        const a = document.createElement('a');
        a.href = url;
        a.download = name;
        a.click();
        URL.revokeObjectURL(url);
        this.busy.set(false);
      },
      error: (err) => this.fail(err),
    });
  }

  private loadExports() {
    this.service.getExports().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (list) => {
        this.exports.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.fail(err);
      },
    });
  }

  private fail(err: { error?: { message?: string } }) {
    this.busy.set(false);
    this.snackBar.open(err?.error?.message ?? this.translate.instant('exports.loadError'),
      this.translate.instant('common.close'), { duration: 6000 });
  }
}
