import { Component, DestroyRef, LOCALE_ID, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe, formatNumber } from '@angular/common';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { forkJoin, switchMap, of, Observable } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { PurchaseService } from './purchase.service';
import { BookingCostDialogComponent, BookingCostDialogData } from './booking-cost-dialog.component';
import { InstallmentPaymentDialogComponent } from './installment-payment-dialog.component';
import { InstallmentEditDialogComponent } from './installment-edit-dialog.component';
import { ConfirmDialogComponent } from '../../shared/components/confirm-dialog.component';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import {
  BookingActivity, BookingCost, BookingLine, Installment, PurchaseSummary, PurchaseSummaryCost, TrafficLight,
} from '../../shared/models';

const LIGHT_BADGE: Record<TrafficLight, string> = { green: 'badge-success', orange: 'badge-warning', red: 'badge-danger' };

/**
 * Inkoop bij een boeking (fase 1 voorstel leveranciersbetalingen, §12.1 en §16): per onderdeel verkoop, inkoop en marge,
 * de inkoopposten met hun termijnen en betalingen, en drie stoplichten (boeker, leveranciers, dekking). Alleen met
 * PURCHASE_READ; wijzigen met PURCHASE_CREATE / PURCHASE_UPDATE / PURCHASE_DELETE. Komt nooit in het boekerportaal.
 */
@Component({
  selector: 'app-booking-purchase-card',
  standalone: true,
  imports: [
    DatePipe, MatCardModule, MatButtonModule, MatIconModule, MatTooltipModule, MatDialogModule, MatSnackBarModule,
    TranslatePipe, MoneyPipe,
  ],
  template: `
    <mat-card class="detail-card purchase-card">
      <mat-card-header>
        <mat-card-title>{{ 'purchase.title' | translate }}</mat-card-title>
        @if (can('PURCHASE_CREATE')) {
          <button mat-stroked-button class="act-create add-cost-btn" (click)="addCost()">
            <mat-icon>add</mat-icon> {{ 'purchase.add' | translate }}
          </button>
        }
      </mat-card-header>
      <mat-card-content>
        @if (summary(); as s) {
          <div class="totals">
            <div class="total"><span class="label">{{ 'purchase.sales' | translate }}</span><span class="value">{{ s.salesTotal | money }}</span></div>
            <div class="total"><span class="label">{{ 'purchase.purchase' | translate }}</span><span class="value">{{ s.purchaseTotal | money }}</span></div>
            <div class="total"><span class="label">{{ 'purchase.paidToSuppliers' | translate }}</span><span class="value">{{ s.paidToSuppliers | money }}</span></div>
            <div class="total">
              <span class="label">{{ 'purchase.open' | translate }}</span>
              <span class="value">{{ s.openToSuppliers | money }}</span>
              @if (s.overdueToSuppliers > 0) {
                <span class="sub overdue">{{ 'purchase.overdue' | translate }}: {{ s.overdueToSuppliers | money }}</span>
              }
            </div>
            <div class="total"><span class="label">{{ 'purchase.received' | translate }}</span><span class="value">{{ s.receivedFromBooker | money }}</span></div>
            <div class="total margin" [matTooltip]="'purchase.marginHint' | translate">
              <span class="label">{{ 'purchase.margin' | translate }} <mat-icon class="info">info_outline</mat-icon></span>
              <span class="value">{{ s.margin | money }}@if (s.marginPercentage !== null) { <small> ({{ s.marginPercentage }}%)</small> }</span>
            </div>
          </div>

          <div class="lights">
            <span class="badge light-booker {{ badge(s.bookerLight) }}" [matTooltip]="'purchase.lightHints.booker.' + s.bookerLight | translate">
              {{ 'purchase.lights.booker' | translate }}</span>
            @if (s.suppliersLight) {
              <span class="badge light-suppliers {{ badge(s.suppliersLight) }}" [matTooltip]="'purchase.lightHints.suppliers.' + s.suppliersLight | translate">
                {{ 'purchase.lights.suppliers' | translate }}</span>
            }
            <span class="badge light-coverage {{ badge(s.coverageLight) }}" [matTooltip]="'purchase.lightHints.coverage.' + s.coverageLight | translate">
              {{ 'purchase.lights.coverage' | translate }}</span>
          </div>

          @for (part of s.parts; track part.partId) {
            <section class="part" [attr.data-type]="part.type">
              <header class="part-header">
                <div class="part-title">
                  <strong>{{ part.type === 'booking' ? ('purchase.wholeBooking' | translate) : part.label }}</strong>
                  @if (part.fromDate) {
                    <span class="muted">{{ part.fromDate | date:'dd-MM-yyyy' }}@if (part.untilDate && part.untilDate !== part.fromDate) { – {{ part.untilDate | date:'dd-MM-yyyy' }} }</span>
                  }
                </div>
                <div class="part-amounts">
                  @if (part.salesPrice !== null) { <span>{{ 'purchase.sales' | translate }} {{ part.salesPrice | money }}</span> }
                  <span>{{ 'purchase.purchase' | translate }} {{ part.purchasePrice | money }}</span>
                  @if (part.margin !== null) { <span class="part-margin">{{ 'purchase.margin' | translate }} {{ part.margin | money }}</span> }
                </div>
              </header>
              @if (part.costs.length === 0) {
                <p class="muted no-costs">{{ 'purchase.noCostsForPart' | translate }}</p>
              }
              @for (row of part.costs; track row.bookingCostId) {
                @let cost = costById().get(row.bookingCostId);
                <div class="cost" [attr.data-id]="row.bookingCostId">
                  <div class="cost-main">
                    <button mat-icon-button class="expand-btn" (click)="toggle(row.bookingCostId)"
                            [attr.aria-expanded]="expanded().has(row.bookingCostId)">
                      <mat-icon>{{ expanded().has(row.bookingCostId) ? 'expand_less' : 'expand_more' }}</mat-icon>
                    </button>
                    <div class="cost-what">
                      <div class="cost-title">{{ row.description }}</div>
                      <div class="sub">
                        {{ 'purchase.methods.' + row.purchaseMethod | translate }} · {{ 'purchase.categories.' + row.category | translate }}
                        @if (row.supplierName) {
                          · {{ row.supplierName }}
                          @if (cost?.supplierListed === false) {
                            <span class="badge badge-neutral unlisted-badge" [matTooltip]="'purchase.unlistedSupplierHint' | translate">{{ 'purchase.unlistedSupplier' | translate }}</span>
                          }
                        }
                        @if (cost?.supplierReference) { · {{ cost?.supplierReference }} }
                      </div>
                    </div>
                    <div class="cost-amounts cell-num">
                      <div>{{ row.purchasePrice | money }}</div>
                      <div class="sub">{{ 'purchase.priceStatus.' + row.priceStatus | translate }}</div>
                    </div>
                    <span class="badge check-badge {{ badge(row.light) }}">{{ 'purchase.checks.' + row.check | translate }}</span>
                    <div class="cost-actions">
                      @if (row.purchaseMethod === 'on_account' && row.priceStatus === 'estimated' && can('PURCHASE_UPDATE')) {
                        <button mat-stroked-button class="act-update confirm-btn" [matTooltip]="'purchase.confirmHint' | translate"
                                [disabled]="busy()" (click)="confirm(row)">
                          <mat-icon>verified</mat-icon> {{ 'purchase.confirm' | translate }}
                        </button>
                      }
                      @if (cost && can('PURCHASE_UPDATE')) {
                        <button mat-icon-button class="act-update edit-btn" [attr.aria-label]="'common.edit' | translate" (click)="editCost(cost)">
                          <mat-icon>edit</mat-icon>
                        </button>
                      }
                      @if (can('PURCHASE_DELETE')) {
                        <button mat-icon-button class="act-delete delete-btn" [attr.aria-label]="'common.delete' | translate" (click)="deleteCost(row)">
                          <mat-icon>delete</mat-icon>
                        </button>
                      }
                    </div>
                  </div>

                  @if (cost && expanded().has(row.bookingCostId)) {
                    <div class="cost-detail">
                      @if (cost.defaultScheduleUsed) {
                        <p class="note"><mat-icon>info_outline</mat-icon> {{ 'purchase.defaultScheduleUsed' | translate }}</p>
                      }
                      @if (cost.coverageAcknowledgedAt) {
                        <p class="note warn"><mat-icon>warning_amber</mat-icon> {{ 'purchase.coverageAcknowledged' | translate }}
                          ({{ cost.coverageAcknowledgedAt | date:'dd-MM-yyyy HH:mm' }})</p>
                      }
                      @if (cost.installments.length > 0) {
                        <table class="installments zebra-rows">
                          <thead>
                            <tr>
                              <th>{{ 'purchase.installment' | translate }}</th>
                              <th>{{ 'purchase.dueDate' | translate }}</th>
                              <th class="cell-num">{{ 'common.amount' | translate }}</th>
                              <th class="cell-num">{{ 'common.paid' | translate }}</th>
                              <th>{{ 'common.status' | translate }}</th>
                              <th></th>
                            </tr>
                          </thead>
                          <tbody>
                            @for (i of cost.installments; track i.bookingCostInstallmentId; let last = $last) {
                              <tr class="installment" [attr.data-status]="i.status">
                                <td>{{ 'purchase.kinds.' + i.kind | translate }}</td>
                                <td>
                                  @if (i.awaitingInvoice) {
                                    <span [matTooltip]="'purchase.awaitingInvoiceHint' | translate: { days: i.invoiceOffsetDays ?? 30 }">
                                      {{ 'purchase.expectedDate' | translate }} {{ i.dueDate | date:'dd-MM-yyyy' }}</span>
                                  } @else {
                                    {{ i.dueDate | date:'dd-MM-yyyy' }}
                                  }
                                  @if (i.overdue) { <span class="badge badge-danger">{{ 'purchase.overdueBadge' | translate }}</span> }
                                </td>
                                <td class="cell-num">{{ i.amount | money }}</td>
                                <td class="cell-num">{{ i.paidAmount | money }}</td>
                                <td><span class="badge {{ statusBadge(i) }}">{{ 'purchase.statuses.' + i.status | translate }}</span></td>
                                <td class="row-buttons">
                                  @if (isOpen(i) && can('PURCHASE_UPDATE')) {
                                    <button mat-stroked-button class="act-create pay-btn" (click)="registerPayment(i)">
                                      <mat-icon>payments</mat-icon> {{ 'purchase.registerPayment' | translate }}
                                    </button>
                                    @if (!i.releasedAt && i.kind !== 'credit') {
                                      <button mat-icon-button class="act-update release-btn" [matTooltip]="'purchase.release' | translate"
                                              (click)="release(i)"><mat-icon>lock_open</mat-icon></button>
                                    }
                                    <button mat-icon-button class="act-update edit-installment-btn" [matTooltip]="'purchase.editInstallment' | translate"
                                            (click)="editInstallment(i, last)"><mat-icon>edit_calendar</mat-icon></button>
                                  }
                                </td>
                              </tr>
                              @for (p of i.payments; track p.supplierPaymentId) {
                                <tr class="payment">
                                  <td colspan="2" class="muted">
                                    <mat-icon class="inline">subdirectory_arrow_right</mat-icon>
                                    {{ p.paymentDate | date:'dd-MM-yyyy' }} · {{ 'purchase.paymentMethods.' + p.paymentMethod | translate }}
                                    @if (p.note) { · {{ p.note }} }
                                  </td>
                                  <td class="cell-num muted">{{ p.amount | money }}</td>
                                  <td colspan="3" class="row-buttons">
                                    @if (p.receiptFileName) {
                                      <button mat-button class="view-receipt-btn" (click)="viewReceipt(p.supplierPaymentId)">
                                        <mat-icon>receipt_long</mat-icon> {{ 'purchase.viewReceipt' | translate }}
                                      </button>
                                    }
                                    @if (can('PURCHASE_UPDATE')) {
                                      <button mat-button class="upload-receipt-btn" (click)="pickReceipt(p.supplierPaymentId, receiptInput)">
                                        <mat-icon>attach_file</mat-icon> {{ 'purchase.uploadReceipt' | translate }}
                                      </button>
                                    }
                                    @if (can('PURCHASE_DELETE')) {
                                      <button mat-icon-button class="act-delete delete-payment-btn" [matTooltip]="'purchase.deletePayment' | translate"
                                              (click)="deletePayment(p.supplierPaymentId)"><mat-icon>delete_outline</mat-icon></button>
                                    }
                                  </td>
                                </tr>
                              }
                            }
                          </tbody>
                        </table>
                      }
                      @if (cost.priceChanges.length > 0) {
                        <div class="price-changes">
                          <div class="sub-title">{{ 'purchase.priceChanges' | translate }}</div>
                          <ul>
                            @for (c of cost.priceChanges; track c.bookingCostPriceChangeId) {
                              <li>{{ c.createdAt | date:'dd-MM-yyyy HH:mm' }} · {{ c.oldPrice | money }} → {{ c.newPrice | money }}
                                · {{ 'purchase.reasons.' + c.reason | translate }}@if (c.automatic) { ({{ 'purchase.automatic' | translate }}) }</li>
                            }
                          </ul>
                        </div>
                      }
                    </div>
                  }
                </div>
              }
            </section>
          } @empty {
            <p class="muted">{{ 'purchase.empty' | translate }}</p>
          }
        } @else {
          <p class="muted">{{ 'purchase.intro' | translate }}</p>
        }
        <input #receiptInput type="file" hidden accept="application/pdf,image/jpeg,image/png,image/webp"
               (change)="onReceiptChosen($event)" />
      </mat-card-content>
    </mat-card>
  `,
  styles: [`
    .purchase-card mat-card-header { display: flex; align-items: center; justify-content: space-between; }
    .totals { display: grid; grid-template-columns: repeat(auto-fit, minmax(140px, 1fr)); gap: 8px 16px; margin: 8px 0 12px; }
    .total { display: flex; flex-direction: column; }
    .total .label { font-size: 12px; color: var(--ui-text-muted); display: flex; align-items: center; gap: 2px; }
    .total .value { font-weight: 500; white-space: nowrap; }
    .total .sub { font-size: 12px; }
    .overdue { color: var(--act-delete, #c62828); }
    .info { font-size: 14px; width: 14px; height: 14px; }
    .lights { display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 12px; }
    .part { border-top: 1px solid var(--ui-border, #e0e0e0); padding: 8px 0; }
    .part-header { display: flex; justify-content: space-between; gap: 12px; flex-wrap: wrap; align-items: baseline; }
    .part-title { display: flex; gap: 8px; align-items: baseline; }
    .part-amounts { display: flex; gap: 12px; font-size: 13px; color: var(--ui-text-muted); }
    .part-margin { color: inherit; font-weight: 500; }
    .muted { color: var(--ui-text-muted); }
    .no-costs { margin: 4px 0 0; font-size: 13px; }
    .cost { margin: 6px 0; border-radius: 6px; background: var(--ui-surface-alt, rgba(0,0,0,0.02)); }
    .cost-main { display: flex; align-items: center; gap: 8px; padding: 4px 8px 4px 0; }
    .cost-what { flex: 1; min-width: 0; }
    .cost-title { font-weight: 500; }
    .sub { font-size: 12px; color: var(--ui-text-muted); }
    .cost-amounts { text-align: right; }
    .cost-actions { display: flex; align-items: center; gap: 2px; }
    .unlisted-badge { margin-left: 4px; }
    .cost-detail { padding: 0 12px 8px 48px; }
    .note { display: flex; align-items: center; gap: 6px; font-size: 13px; margin: 4px 0; color: var(--ui-text-muted); }
    .note.warn { color: var(--act-send, #c2410c); }
    .note mat-icon { font-size: 18px; width: 18px; height: 18px; }
    table.installments { width: 100%; border-collapse: collapse; font-size: 13px; }
    table.installments th { text-align: left; font-weight: 500; color: var(--ui-text-muted); padding: 4px; }
    table.installments td { padding: 4px; vertical-align: middle; }
    .row-buttons { text-align: right; white-space: nowrap; }
    .inline { font-size: 16px; width: 16px; height: 16px; vertical-align: middle; }
    .price-changes { margin-top: 8px; font-size: 13px; }
    .price-changes ul { margin: 4px 0 0; padding-left: 18px; }
    .sub-title { font-weight: 500; }
  `],
})
export class BookingPurchaseCardComponent {
  private purchaseService = inject(PurchaseService);
  private authService = inject(AuthService);
  private dialog = inject(MatDialog);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);
  private locale = inject(LOCALE_ID);

  readonly bookingId = input.required<string>();
  /** Regels en activiteiten van de boeking: om een post aan een onderdeel te hangen, en om te herladen na een wijziging. */
  readonly lines = input<BookingLine[]>([]);
  readonly activities = input<BookingActivity[]>([]);

  summary = signal<PurchaseSummary | null>(null);
  costs = signal<BookingCost[]>([]);
  costById = computed(() => new Map(this.costs().map((c) => [c.bookingCostId, c])));
  expanded = signal<Set<string>>(new Set());
  busy = signal(false);
  private receiptForPayment: string | null = null;

  constructor() {
    // Opnieuw laden als de boeking, haar regels of activiteiten veranderen (verkoopprijzen en onderdelen).
    effect(() => {
      this.bookingId();
      this.lines();
      this.activities();
      untracked(() => this.load());
    });
  }

  can(authority: string): boolean {
    return this.authService.hasAuthority(authority);
  }

  badge(light: TrafficLight | null): string {
    return light ? LIGHT_BADGE[light] : 'badge-neutral';
  }

  statusBadge(i: Installment): string {
    if (i.overdue) return 'badge-danger';
    switch (i.status) {
      case 'paid': return 'badge-success';
      case 'cancelled': return 'badge-neutral';
      case 'partially_paid':
      case 'in_payment_run':
      case 'released': return 'badge-update';
      default: return 'badge-info';
    }
  }

  isOpen(i: Installment): boolean {
    return i.status !== 'paid' && i.status !== 'cancelled';
  }

  toggle(costId: string) {
    this.expanded.update((set) => {
      const next = new Set(set);
      if (next.has(costId)) next.delete(costId); else next.add(costId);
      return next;
    });
  }

  load() {
    const bookingId = this.bookingId();
    forkJoin({
      summary: this.purchaseService.getSummary(bookingId),
      costs: this.purchaseService.getByBooking(bookingId),
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ summary, costs }) => {
        this.summary.set(summary);
        this.costs.set(costs);
      },
      error: () => this.summary.set(null),
    });
  }

  addCost() {
    this.openCostDialog({ bookingId: this.bookingId(), lines: this.lines(), activities: this.activities() });
  }

  editCost(cost: BookingCost) {
    this.openCostDialog({ bookingId: this.bookingId(), lines: this.lines(), activities: this.activities(), cost });
  }

  /** Bevestigen: eerst de dekking (§12.4); bij te weinig ontvangen een gewone waarschuwing, nooit een blokkade. */
  confirm(row: PurchaseSummaryCost) {
    this.busy.set(true);
    this.purchaseService.coverageCheck(row.bookingCostId).pipe(
      switchMap((check) => {
        if (!check.warning) return of(false);
        const after = check.paidToSuppliers + check.committedToSuppliers + check.thisCost;
        return this.dialog.open(ConfirmDialogComponent, {
          data: {
            title: this.translate.instant('purchase.coverageTitle'),
            message: this.translate.instant('purchase.coverageMessage',
              { received: this.money(check.receivedFromBooker), after: this.money(after) }),
            confirmLabel: this.translate.instant('purchase.coverageConfirm'),
            confirmColor: 'warn',
          },
        }).afterClosed().pipe(switchMap((ok) => (ok ? of(true) : of(null))));
      }),
      switchMap((acknowledge): Observable<BookingCost | null> =>
        acknowledge === null ? of(null) : this.purchaseService.confirm(row.bookingCostId, acknowledge)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: (cost) => {
        this.busy.set(false);
        if (!cost) return;
        this.expanded.update((set) => new Set(set).add(cost.bookingCostId));
        this.notify('purchase.confirmed');
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.fail(err);
      },
    });
  }

  deleteCost(row: PurchaseSummaryCost) {
    this.dialog.open(ConfirmDialogComponent, {
      data: {
        message: this.translate.instant('purchase.deleteConfirm', { name: row.description }),
        confirmLabel: this.translate.instant('common.delete'),
        confirmColor: 'warn',
      },
    }).afterClosed().pipe(
      switchMap((ok) => (ok ? this.purchaseService.delete(row.bookingCostId).pipe(switchMap(() => of(true))) : of(false))),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: (deleted) => {
        if (!deleted) return;
        this.notify('common.deleted');
        this.load();
      },
      error: (err) => this.fail(err, err?.status === 409 ? 'purchase.deleteBlocked' : undefined),
    });
  }

  registerPayment(installment: Installment) {
    this.dialog.open(InstallmentPaymentDialogComponent, { data: { installment }, width: '520px' })
      .afterClosed().pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((cost?: BookingCost) => {
        if (!cost) return;
        this.notify('purchase.paymentRegistered');
        this.load();
      });
  }

  editInstallment(installment: Installment, isLast: boolean) {
    this.dialog.open(InstallmentEditDialogComponent, { data: { installment, isLast }, width: '480px' })
      .afterClosed().pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((cost?: BookingCost) => {
        if (cost) this.load();
      });
  }

  release(installment: Installment) {
    this.purchaseService.releaseInstallment(installment.bookingCostInstallmentId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.notify('purchase.released');
          this.load();
        },
        error: (err) => this.fail(err),
      });
  }

  deletePayment(supplierPaymentId: string) {
    this.dialog.open(ConfirmDialogComponent, {
      data: {
        message: this.translate.instant('purchase.deletePaymentConfirm'),
        confirmLabel: this.translate.instant('common.delete'),
        confirmColor: 'warn',
      },
    }).afterClosed().pipe(
      switchMap((ok) => (ok ? this.purchaseService.deletePayment(supplierPaymentId) : of(null))),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: (cost) => {
        if (!cost) return;
        this.notify('common.deleted');
        this.load();
      },
      error: (err) => this.fail(err),
    });
  }

  pickReceipt(supplierPaymentId: string, input: HTMLInputElement) {
    this.receiptForPayment = supplierPaymentId;
    input.value = '';
    input.click();
  }

  onReceiptChosen(event: Event) {
    const file = (event.target as HTMLInputElement).files?.[0];
    const paymentId = this.receiptForPayment;
    this.receiptForPayment = null;
    if (!file || !paymentId) return;
    this.purchaseService.attachReceipt(paymentId, file).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.notify('purchase.receiptAdded');
        this.load();
      },
      error: () => this.fail(null, 'purchase.receiptError'),
    });
  }

  viewReceipt(supplierPaymentId: string) {
    this.purchaseService.receipt(supplierPaymentId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        window.open(url, '_blank', 'noopener');
        setTimeout(() => URL.revokeObjectURL(url), 60_000);
      },
      error: (err) => this.fail(err),
    });
  }

  private openCostDialog(data: BookingCostDialogData) {
    this.dialog.open(BookingCostDialogComponent, { data, width: '640px', maxWidth: '95vw' })
      .afterClosed().pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((cost?: BookingCost) => {
        if (!cost) return;
        this.notify('common.saved');
        this.load();
      });
  }

  private money(value: number): string {
    return `€ ${formatNumber(value, this.locale, '1.2-2')}`;
  }

  private notify(key: string) {
    this.snackBar.open(this.translate.instant(key), this.translate.instant('common.close'), { duration: 3000 });
  }

  private fail(err: { error?: { message?: string } } | null, key?: string) {
    const message = key ? this.translate.instant(key) : err?.error?.message ?? this.translate.instant('purchase.error');
    this.snackBar.open(message, this.translate.instant('common.close'), { duration: 6000 });
  }
}
