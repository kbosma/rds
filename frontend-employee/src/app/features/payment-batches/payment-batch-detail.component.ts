import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { DatePipe } from '@angular/common';
import { Observable } from 'rxjs';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { ConfirmService } from '../../shared/services/confirm.service';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { PaymentBatch, PaymentBatchItem, PaymentBatchPayment } from '../../shared/models';
import { batchStatusBadge, paymentStatusBadge } from '../purchase-invoices/invoice-status';
import { PaymentBatchService } from './payment-batch.service';

/**
 * Eén betaalrun (§7.3): per leverancier één overboeking met de termijnen eronder, waarschuwingen (dekking, net
 * gewijzigd IBAN), overgeslagen leveranciers. Concept → goedkeuren (vier ogen) → bestand downloaden → betaald.
 */
@Component({
  selector: 'app-payment-batch-detail',
  standalone: true,
  imports: [
    RouterLink, DatePipe, MatCardModule, MatButtonModule, MatIconModule, MatProgressSpinnerModule, MatSnackBarModule,
    TranslatePipe, MoneyPipe,
  ],
  template: `
    <a routerLink="/payment-batches" class="back-link">
      <mat-icon>arrow_back</mat-icon> {{ 'batches.back' | translate }}
    </a>

    @if (loading()) {
      <div class="loading"><mat-spinner diameter="40"></mat-spinner></div>
    } @else if (batch(); as b) {
      <h1 class="page-title">
        {{ 'batches.batch' | translate }} {{ b.createdAt | date:'dd-MM-yyyy' }}
        <span class="badge {{ statusBadge(b.status) }} status-badge">{{ 'batches.statuses.' + b.status | translate }}</span>
      </h1>

      <div class="summary">
        <div><span class="label">{{ 'batches.payUntil' | translate }}</span> {{ b.payUntilDate | date:'dd-MM-yyyy' }}</div>
        <div><span class="label">{{ 'batches.executionDate' | translate }}</span> {{ b.executionDate | date:'dd-MM-yyyy' }}</div>
        <div><span class="label">{{ 'batches.bankAccount' | translate }}</span> {{ b.bankAccountIban }} ({{ b.bankAccountHolder }})</div>
        <div><span class="label">{{ 'batches.transfers' | translate }}</span> {{ b.payments.length }}</div>
        <div><span class="label">{{ 'common.total' | translate }}</span> <strong class="batch-total">{{ b.totalAmount | money }}</strong></div>
      </div>

      @if (b.status === 'draft' && b.secondPersonNeeded) {
        <p class="banner banner-info four-eyes-hint">{{ 'batches.fourEyesHint' | translate }}</p>
      }
      @if (b.status === 'file_created') {
        <p class="banner banner-info file-hint">
          {{ 'batches.fileCreatedHint' | translate }}
          <a routerLink="/bank-statements" class="bank-statement-link">{{ 'batches.toBankStatement' | translate }}</a>
        </p>
      }

      <div class="actions top-actions">
        @if (canCancel()) {
          <button mat-stroked-button class="act-delete cancel-btn" (click)="cancel()" [disabled]="busy()">
            <mat-icon>block</mat-icon> {{ 'batches.cancel' | translate }}
          </button>
        }
        @if (canApprove()) {
          <button mat-raised-button color="primary" class="approve-btn" (click)="approve()" [disabled]="busy() || b.payments.length === 0">
            <mat-icon>check</mat-icon> {{ 'batches.approve' | translate }}
          </button>
        }
        @if (canDownload()) {
          <button mat-raised-button color="primary" class="download-btn" (click)="download()" [disabled]="busy()">
            <mat-icon>download</mat-icon> {{ 'batches.download' | translate }}
          </button>
        }
        @if (canMark() && hasSent()) {
          <button mat-stroked-button class="act-create all-paid-btn" (click)="markAllPaid()" [disabled]="busy()">
            <mat-icon>done_all</mat-icon> {{ 'batches.allPaid' | translate }}
          </button>
        }
      </div>

      @for (p of b.payments; track p.supplierPaymentId) {
        <mat-card class="section-card payment-card">
          <mat-card-header>
            <mat-card-title>
              {{ p.supplierName }} — {{ p.amount | money }}
              <span class="badge {{ paymentBadge(p) }}">{{ 'batches.paymentStatuses.' + p.status | translate }}</span>
            </mat-card-title>
          </mat-card-header>
          <mat-card-content>
            <div class="payment-meta">
              <span>{{ p.iban }} · {{ p.accountHolder }}</span>
              <span class="muted">{{ 'batches.remittance' | translate }}: {{ p.remittanceInfo }}</span>
              @if (p.status === 'paid' && p.paymentDate) { <span class="muted">{{ 'common.paid' | translate }} {{ p.paymentDate | date:'dd-MM-yyyy' }}</span> }
            </div>
            @if (p.ibanRecentlyChanged) {
              <p class="banner banner-warning iban-warning"><mat-icon>warning</mat-icon> {{ 'batches.ibanRecentlyChanged' | translate }}</p>
            }
            <table class="simple-table items-table">
              <thead><tr>
                <th>{{ 'invoices.booking' | translate }}</th>
                <th>{{ 'common.description' | translate }}</th>
                <th>{{ 'purchase.installment' | translate }}</th>
                <th>{{ 'purchase.dueDate' | translate }}</th>
                <th class="cell-num">{{ 'common.amount' | translate }}</th>
                <th></th>
              </tr></thead>
              <tbody>
                @for (i of p.items; track i.bookingCostInstallmentId) {
                  <tr class="item-row" [class.coverage-red]="i.coverageRed">
                    <td class="cell-nowrap">
                      @if (i.bookingId) { <a [routerLink]="['/bookings', i.bookingId]">{{ i.bookingNumber }}</a> }
                    </td>
                    <td>
                      {{ i.description }}
                      @if (i.supplierReference) { <span class="muted small">({{ i.supplierReference }})</span> }
                      @if (i.coverageRed) {
                        <span class="badge badge-danger coverage-badge" [title]="'batches.coverageRedHint' | translate">
                          {{ 'batches.coverageRed' | translate }}
                        </span>
                      }
                    </td>
                    <td>{{ 'purchase.kinds.' + i.kind | translate }}</td>
                    <td class="cell-nowrap">{{ i.dueDate | date:'dd-MM-yyyy' }}</td>
                    <td class="cell-num">{{ i.amount | money }}</td>
                    <td class="actions-cell">
                      @if (canEdit() && p.items.length > 1) {
                        <button mat-icon-button class="act-delete remove-item-btn" (click)="removeItem(p, i)"
                                [attr.aria-label]="'batches.removeItem' | translate" [title]="'batches.removeItem' | translate">
                          <mat-icon>remove_circle_outline</mat-icon>
                        </button>
                      }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
            <div class="actions payment-actions">
              @if (canEdit()) {
                <button mat-stroked-button class="act-delete remove-payment-btn" (click)="removePayment(p)">
                  <mat-icon>remove_circle</mat-icon> {{ 'batches.removePayment' | translate }}
                </button>
              }
              @if (canMark() && p.status === 'sent') {
                <button mat-stroked-button class="act-delete failed-btn" (click)="markFailed(p)" [disabled]="busy()">
                  <mat-icon>error_outline</mat-icon> {{ 'batches.failed' | translate }}
                </button>
                <button mat-stroked-button class="act-create paid-btn" (click)="markPaid(p)" [disabled]="busy()">
                  <mat-icon>check</mat-icon> {{ 'batches.paid' | translate }}
                </button>
              }
            </div>
          </mat-card-content>
        </mat-card>
      } @empty {
        <p class="muted">{{ 'batches.noPayments' | translate }}</p>
      }

      @if (b.skipped.length > 0) {
        <mat-card class="section-card skipped-card">
          <mat-card-header><mat-card-title>{{ 'batches.skippedTitle' | translate }}</mat-card-title></mat-card-header>
          <mat-card-content>
            <table class="simple-table skipped-table">
              <tbody>
                @for (s of b.skipped; track s.supplierId + s.reason) {
                  <tr class="skipped-row">
                    <td><a [routerLink]="['/suppliers', s.supplierId]">{{ s.supplierName }}</a></td>
                    <td class="cell-num">{{ s.amount | money }}</td>
                    <td>{{ 'batches.skipReasons.' + s.reason | translate }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </mat-card-content>
        </mat-card>
      }
    }
  `,
  styles: [`
    .status-badge { margin-left: 8px; vertical-align: middle; font-size: 13px; }
    .summary { display: flex; flex-wrap: wrap; gap: 8px 28px; margin-bottom: 12px; }
    .label { color: var(--ui-text-muted); margin-right: 4px; }
    .banner { display: flex; align-items: center; gap: 6px; padding: 8px 12px; border-radius: 6px; margin: 8px 0; }
    .banner-info { background: color-mix(in srgb, var(--act-info) 12%, #fff); }
    .banner-warning { background: color-mix(in srgb, var(--act-send) 15%, #fff); }
    .top-actions { display: flex; justify-content: flex-end; gap: 8px; flex-wrap: wrap; margin: 8px 0; }
    .payment-card { max-width: 980px; }
    .payment-card mat-card-title .badge { margin-left: 8px; font-size: 12px; }
    .payment-meta { display: flex; flex-wrap: wrap; gap: 6px 20px; margin-bottom: 8px; }
    .muted { color: var(--ui-text-muted); }
    .small { font-size: 12px; }
    .simple-table { width: 100%; border-collapse: collapse; font-size: 13px; }
    .simple-table th { text-align: left; font-weight: 500; color: var(--ui-text-muted); padding: 6px 8px; border-bottom: 1px solid #e0e0e0; }
    .simple-table td { padding: 6px 8px; border-bottom: 1px solid #f0f0f0; }
    .simple-table tbody tr:nth-child(even) { background: #fafafa; }
    .badge { margin-left: 4px; }
    .payment-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 8px; }
    .skipped-card { max-width: 980px; }
  `],
})
export class PaymentBatchDetailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private service = inject(PaymentBatchService);
  private auth = inject(AuthService);
  private confirmService = inject(ConfirmService);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);

  loading = signal(true);
  busy = signal(false);
  batch = signal<PaymentBatch | null>(null);

  private status = computed(() => this.batch()?.status);
  /** Inzien vanuit de lijst (`?readonly=true`): geen enkele knop die iets wijzigt (ook downloaden niet, dat zet de status door). */
  readOnly = signal(this.route.snapshot.queryParamMap.get('readonly') === 'true');
  private can = (a: string) => !this.readOnly() && !!this.auth.currentUser() && this.auth.hasAuthority(a);
  canEdit = computed(() => this.status() === 'draft' && this.can('SUPPLIER_PAYMENT_CREATE'));
  canApprove = computed(() => this.status() === 'draft' && this.can('SUPPLIER_PAYMENT_APPROVE'));
  canDownload = computed(() => (this.status() === 'approved' || this.status() === 'file_created') && this.can('SUPPLIER_PAYMENT_CREATE'));
  canCancel = computed(() => (this.status() === 'draft' || this.status() === 'approved') && this.can('SUPPLIER_PAYMENT_CREATE'));
  canMark = computed(() => this.status() === 'file_created' && this.can('SUPPLIER_PAYMENT_CREATE'));
  hasSent = computed(() => !!this.batch()?.payments.some((p) => p.status === 'sent'));

  ngOnInit() {
    const id = this.route.snapshot.paramMap.get('id')!;
    this.service.getById(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (b) => {
        this.batch.set(b);
        this.loading.set(false);
      },
      error: () => {
        this.notify('batches.notFound');
        this.router.navigate(['/payment-batches']);
      },
    });
  }

  statusBadge = batchStatusBadge;

  paymentBadge(p: PaymentBatchPayment): string {
    return paymentStatusBadge(p.status);
  }

  async removePayment(p: PaymentBatchPayment) {
    if (!await this.confirmService.confirm(this.translate.instant('batches.removePaymentConfirm', { name: p.supplierName }))) return;
    this.run(this.service.removePayment(this.id(), p.supplierPaymentId), 'batches.removed');
  }

  removeItem(p: PaymentBatchPayment, i: PaymentBatchItem) {
    this.run(this.service.removeInstallment(this.id(), p.supplierPaymentId, i.bookingCostInstallmentId), 'batches.removed');
  }

  async approve() {
    if (!await this.confirmService.confirm(this.translate.instant('batches.approveConfirm'))) return;
    this.run(this.service.approve(this.id()), 'batches.approved');
  }

  async cancel() {
    if (!await this.confirmService.confirm(this.translate.instant('batches.cancelConfirm'))) return;
    this.run(this.service.cancel(this.id()), 'batches.cancelled');
  }

  markPaid(p: PaymentBatchPayment) {
    this.run(this.service.markPaid(this.id(), p.supplierPaymentId, {}), 'batches.markedPaid');
  }

  async markFailed(p: PaymentBatchPayment) {
    if (!await this.confirmService.confirm(this.translate.instant('batches.failedConfirm', { name: p.supplierName }))) return;
    this.run(this.service.markFailed(this.id(), p.supplierPaymentId, {}), 'batches.markedFailed');
  }

  async markAllPaid() {
    if (!await this.confirmService.confirm(this.translate.instant('batches.allPaidConfirm'))) return;
    this.run(this.service.markAllPaid(this.id(), {}), 'batches.markedPaid');
  }

  /** Download het betaalbestand; de eerste keer zet de server de overboekingen op verstuurd. */
  download() {
    this.busy.set(true);
    this.service.pain001(this.id()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (response) => {
        const disposition = response.headers.get('Content-Disposition') ?? '';
        const name = /filename="?([^";]+)"?/.exec(disposition)?.[1] ?? 'betaalrun.xml';
        const url = URL.createObjectURL(response.body!);
        const a = document.createElement('a');
        a.href = url;
        a.download = name;
        a.click();
        URL.revokeObjectURL(url);
        // De status is veranderd (bestand gemaakt): opnieuw laden.
        this.service.getById(this.id()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe((b) => {
          this.batch.set(b);
          this.busy.set(false);
        });
      },
      error: (err) => this.fail(err),
    });
  }

  private id(): string {
    return this.batch()!.paymentBatchId;
  }

  private run(request: Observable<PaymentBatch>, messageKey: string) {
    this.busy.set(true);
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (b) => {
        this.busy.set(false);
        this.batch.set(b);
        this.notify(messageKey);
      },
      error: (err) => this.fail(err),
    });
  }

  private fail(err: { error?: { message?: string } } | null) {
    this.busy.set(false);
    this.snackBar.open(err?.error?.message ?? this.translate.instant('common.saveError'), this.translate.instant('common.close'), { duration: 7000 });
  }

  private notify(key: string) {
    this.snackBar.open(this.translate.instant(key), this.translate.instant('common.close'), { duration: 3000 });
  }
}
