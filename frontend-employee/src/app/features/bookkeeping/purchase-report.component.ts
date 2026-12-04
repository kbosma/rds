import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatTabsModule } from '@angular/material/tabs';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { PeriodReport, SupplierReport } from '../../shared/models';
import { BookkeepingService } from './bookkeeping.service';
import { isoDate, lastMonth } from './periods';

/**
 * Rapportage inkoop: per periode (verkoop, inkoop en marge van de reizen die in de periode vertrekken, §12.3) en per
 * leverancier (afgesproken, gefactureerd, betaald en open, §12.2). Bedragen zijn inclusief btw.
 */
@Component({
  selector: 'app-purchase-report',
  standalone: true,
  imports: [
    DatePipe, DecimalPipe, RouterLink, ReactiveFormsModule, MatCardModule, MatTableModule, MatTabsModule, MatFormFieldModule,
    MatInputModule, MatButtonModule, MatIconModule, MatProgressSpinnerModule, MatSnackBarModule, TranslatePipe, MoneyPipe,
  ],
  template: `
    <div class="page-header">
      <h1>{{ 'reports.title' | translate }}</h1>
    </div>
    <p class="intro">{{ 'reports.intro' | translate }}</p>

    <form [formGroup]="form" (ngSubmit)="load()" class="period-form">
      <mat-form-field appearance="outline">
        <mat-label>{{ 'reports.from' | translate }}</mat-label>
        <input matInput type="date" formControlName="from" class="period-from" />
      </mat-form-field>
      <mat-form-field appearance="outline">
        <mat-label>{{ 'reports.until' | translate }}</mat-label>
        <input matInput type="date" formControlName="until" class="period-until" />
      </mat-form-field>
      <button mat-raised-button color="primary" type="submit" class="show-btn" [disabled]="form.invalid || loading()">
        <mat-icon>bar_chart</mat-icon> {{ 'reports.show' | translate }}
      </button>
      <button mat-button type="button" class="last-month-btn" (click)="setLastMonth()">{{ 'reports.lastMonth' | translate }}</button>
      <button mat-button type="button" class="this-year-btn" (click)="setThisYear()">{{ 'reports.thisYear' | translate }}</button>
    </form>

    @if (loading()) {
      <div class="loading"><mat-spinner diameter="40"></mat-spinner></div>
    } @else {
      <mat-tab-group animationDuration="0ms">
        @if (period(); as p) {
          <mat-tab [label]="'reports.perPeriod' | translate">
            <div class="figures">
              <div class="figure"><span class="label">{{ 'reports.trips' | translate }}</span><span class="value trip-count">{{ p.total.bookingCount }}</span></div>
              <div class="figure"><span class="label">{{ 'reports.sold' | translate }}</span><span class="value total-sold">{{ p.total.sold | money }}</span></div>
              <div class="figure"><span class="label">{{ 'reports.received' | translate }}</span><span class="value">{{ p.total.received | money }}</span></div>
              <div class="figure"><span class="label">{{ 'reports.purchased' | translate }}</span><span class="value total-purchased">{{ p.total.purchased | money }}</span></div>
              <div class="figure"><span class="label">{{ 'reports.paid' | translate }}</span><span class="value">{{ p.total.paid | money }}</span></div>
              <div class="figure"><span class="label">{{ 'reports.margin' | translate }}</span>
                <span class="value total-margin">{{ p.total.margin | money }}
                  @if (p.total.marginPercentage !== null) { <small>({{ p.total.marginPercentage | number:'1.1-1' }}%)</small> }
                </span>
              </div>
            </div>
            <p class="hint">{{ 'reports.periodHint' | translate }}</p>
            <div class="table-container section-card">
              <table mat-table [dataSource]="p.trips" class="full-width trip-table">
                <ng-container matColumnDef="booking">
                  <th mat-header-cell *matHeaderCellDef>{{ 'reports.booking' | translate }}</th>
                  <td mat-cell *matCellDef="let t" class="cell-nowrap"><a [routerLink]="['/bookings', t.bookingId]">{{ t.bookingNumber }}</a></td>
                </ng-container>
                <ng-container matColumnDef="booker">
                  <th mat-header-cell *matHeaderCellDef>{{ 'reports.booker' | translate }}</th>
                  <td mat-cell *matCellDef="let t" class="name-cell">{{ t.bookerName ?? '—' }}</td>
                </ng-container>
                <ng-container matColumnDef="departure">
                  <th mat-header-cell *matHeaderCellDef>{{ 'reports.departure' | translate }}</th>
                  <td mat-cell *matCellDef="let t" class="cell-nowrap">{{ t.departure | date:'dd-MM-yyyy' }}</td>
                </ng-container>
                <ng-container matColumnDef="sold">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'reports.sold' | translate }}</th>
                  <td mat-cell *matCellDef="let t" class="cell-num">{{ t.sold | money }}</td>
                </ng-container>
                <ng-container matColumnDef="received">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'reports.received' | translate }}</th>
                  <td mat-cell *matCellDef="let t" class="cell-num">{{ t.received | money }}</td>
                </ng-container>
                <ng-container matColumnDef="purchased">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'reports.purchased' | translate }}</th>
                  <td mat-cell *matCellDef="let t" class="cell-num">{{ t.purchased | money }}</td>
                </ng-container>
                <ng-container matColumnDef="paid">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'reports.paid' | translate }}</th>
                  <td mat-cell *matCellDef="let t" class="cell-num">{{ t.paid | money }}</td>
                </ng-container>
                <ng-container matColumnDef="margin">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'reports.margin' | translate }}</th>
                  <td mat-cell *matCellDef="let t" class="cell-num" [class.negative]="t.margin < 0">
                    {{ t.margin | money }}
                    @if (t.marginPercentage !== null) { <small>({{ t.marginPercentage | number:'1.1-1' }}%)</small> }
                  </td>
                </ng-container>
                <tr mat-header-row *matHeaderRowDef="tripColumns"></tr>
                <tr mat-row *matRowDef="let row; columns: tripColumns" class="trip-row"></tr>
                <tr class="mat-row" *matNoDataRow><td class="mat-cell no-trips" [attr.colspan]="tripColumns.length">{{ 'reports.noTrips' | translate }}</td></tr>
              </table>
            </div>
          </mat-tab>
        }
        @if (suppliers(); as s) {
          <mat-tab [label]="'reports.perSupplier' | translate">
            <p class="hint">{{ 'reports.supplierHint' | translate }}</p>
            <div class="table-container section-card">
              <table mat-table [dataSource]="s.rows" class="full-width supplier-table">
                <ng-container matColumnDef="supplier">
                  <th mat-header-cell *matHeaderCellDef>{{ 'reports.supplier' | translate }}</th>
                  <td mat-cell *matCellDef="let r" class="name-cell">{{ r.supplierName ?? ('reports.noSupplier' | translate) }}</td>
                  <td mat-footer-cell *matFooterCellDef>{{ 'common.total' | translate }}</td>
                </ng-container>
                <ng-container matColumnDef="agreed">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'reports.agreed' | translate }}</th>
                  <td mat-cell *matCellDef="let r" class="cell-num">{{ r.agreed | money }}</td>
                  <td mat-footer-cell *matFooterCellDef class="cell-num">{{ s.total.agreed | money }}</td>
                </ng-container>
                <ng-container matColumnDef="invoiced">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'reports.invoiced' | translate }}</th>
                  <td mat-cell *matCellDef="let r" class="cell-num">{{ r.invoiced | money }}</td>
                  <td mat-footer-cell *matFooterCellDef class="cell-num">{{ s.total.invoiced | money }}</td>
                </ng-container>
                <ng-container matColumnDef="paid">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'reports.paid' | translate }}</th>
                  <td mat-cell *matCellDef="let r" class="cell-num">{{ r.paid | money }}</td>
                  <td mat-footer-cell *matFooterCellDef class="cell-num">{{ s.total.paid | money }}</td>
                </ng-container>
                <ng-container matColumnDef="open">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'reports.open' | translate }}</th>
                  <td mat-cell *matCellDef="let r" class="cell-num">{{ r.open | money }}</td>
                  <td mat-footer-cell *matFooterCellDef class="cell-num">{{ s.total.open | money }}</td>
                </ng-container>
                <ng-container matColumnDef="overdue">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'reports.overdue' | translate }}</th>
                  <td mat-cell *matCellDef="let r" class="cell-num" [class.negative]="r.overdue > 0">{{ r.overdue | money }}</td>
                  <td mat-footer-cell *matFooterCellDef class="cell-num">{{ s.total.overdue | money }}</td>
                </ng-container>
                <ng-container matColumnDef="adjustments">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'reports.adjustments' | translate }}</th>
                  <td mat-cell *matCellDef="let r" class="cell-num">
                    @if (r.invoiceAdjustments > 0) { {{ r.invoiceAdjustments }}× · {{ r.invoiceAdjustmentAmount | money }} } @else { — }
                  </td>
                  <td mat-footer-cell *matFooterCellDef class="cell-num">
                    @if (s.total.invoiceAdjustments > 0) { {{ s.total.invoiceAdjustments }}× · {{ s.total.invoiceAdjustmentAmount | money }} }
                  </td>
                </ng-container>
                <tr mat-header-row *matHeaderRowDef="supplierColumns"></tr>
                <tr mat-row *matRowDef="let row; columns: supplierColumns" class="supplier-row"></tr>
                <tr mat-footer-row *matFooterRowDef="supplierColumns" class="total-row"></tr>
                <tr class="mat-row" *matNoDataRow><td class="mat-cell" [attr.colspan]="supplierColumns.length">{{ 'reports.noCosts' | translate }}</td></tr>
              </table>
            </div>
          </mat-tab>
        }
      </mat-tab-group>
    }
  `,
  styles: [`
    .intro, .hint { color: var(--ui-text-muted); }
    .hint { margin: 12px 0; font-size: 13px; }
    .period-form { display: flex; flex-wrap: wrap; gap: 12px; align-items: baseline; }
    .figures { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 12px; margin-top: 16px; }
    .figure { display: flex; flex-direction: column; padding: 12px 16px; border: 1px solid var(--ui-border, #e0e0e0); border-radius: 8px; }
    .figure .label { font-size: 12px; color: var(--ui-text-muted); }
    .figure .value { font-size: 20px; font-weight: 500; font-variant-numeric: tabular-nums; }
    .figure small, td small { color: var(--ui-text-muted); font-weight: normal; }
    .negative { color: var(--act-delete, #c62828); }
    .total-row td { font-weight: 600; }
    .name-cell { min-width: 180px; }
  `],
})
export class PurchaseReportComponent implements OnInit {
  private service = inject(BookkeepingService);
  private auth = inject(AuthService);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);
  private fb = inject(FormBuilder);

  readonly tripColumns = ['booking', 'booker', 'departure', 'sold', 'received', 'purchased', 'paid', 'margin'];
  readonly supplierColumns = ['supplier', 'agreed', 'invoiced', 'paid', 'open', 'overdue', 'adjustments'];

  form = this.fb.nonNullable.group({
    from: [lastMonth().from, Validators.required],
    until: [lastMonth().until, Validators.required],
  });
  loading = signal(false);
  period = signal<PeriodReport | null>(null);
  suppliers = signal<SupplierReport | null>(null);
  /** Per leverancier toont betaald en open: dat valt onder het recht op leveranciersbetalingen. */
  canSeeSuppliers = computed(() => this.auth.can({ anyOf: ['SUPPLIER_PAYMENT_READ'] }));

  ngOnInit() {
    this.load();
  }

  setLastMonth() {
    this.form.setValue(lastMonth());
    this.load();
  }

  setThisYear() {
    const now = new Date();
    this.form.setValue({ from: `${now.getFullYear()}-01-01`, until: isoDate(new Date(now.getFullYear(), 11, 31)) });
    this.load();
  }

  load() {
    if (this.form.invalid) return;
    const { from, until } = this.form.getRawValue();
    this.loading.set(true);
    this.service.byPeriod(from, until).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (report) => {
        this.period.set(report);
        if (!this.canSeeSuppliers()) {
          this.suppliers.set(null);
          this.loading.set(false);
          return;
        }
        this.service.bySupplier(from, until).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
          next: (s) => {
            this.suppliers.set(s);
            this.loading.set(false);
          },
          error: (err) => this.fail(err),
        });
      },
      error: (err) => this.fail(err),
    });
  }

  private fail(err: { error?: { message?: string } }) {
    this.loading.set(false);
    this.snackBar.open(err?.error?.message ?? this.translate.instant('reports.loadError'),
      this.translate.instant('common.close'), { duration: 6000 });
  }
}
