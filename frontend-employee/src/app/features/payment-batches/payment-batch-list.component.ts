import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { forkJoin, of, catchError } from 'rxjs';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { EmptyStateComponent } from '../../shared/components/empty-state.component';
import { RowActionsComponent } from '../../shared/components/row-actions.component';
import { ConfirmService } from '../../shared/services/confirm.service';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { OrganizationBankAccount, PaymentBatchListItem, PaymentBatchStatus } from '../../shared/models';
import { BankService } from '../purchase-invoices/bank.service';
import { batchStatusBadge } from '../purchase-invoices/invoice-status';
import { PayViaRdsService } from '../organization-settings/pay-via-rds.service';
import { PaymentBatchService } from './payment-batch.service';

function today(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** Betaalruns (§7): overzicht en een nieuwe run maken ("alles wat vervalt tot en met …"). */
@Component({
  selector: 'app-payment-batch-list',
  standalone: true,
  imports: [
    DatePipe, ReactiveFormsModule, MatCardModule, MatTableModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    MatButtonModule, MatIconModule, MatProgressSpinnerModule, MatSnackBarModule, MatTooltipModule, TranslatePipe, EmptyStateComponent,
    MoneyPipe, RowActionsComponent,
  ],
  template: `
    <div class="page-header">
      <h1>{{ 'batches.title' | translate }}</h1>
    </div>
    <p class="intro">{{ 'batches.intro' | translate }}</p>

    @if (!payViaRds.enabled()) {
      <p class="banner pay-via-rds-off">{{ 'batches.payViaRdsOff' | translate }}</p>
    } @else if (canCreate()) {
      <mat-card class="detail-card create-card">
        <mat-card-header><mat-card-title>{{ 'batches.newTitle' | translate }}</mat-card-title></mat-card-header>
        <mat-card-content>
          @if (!loading() && accounts().length === 0) {
            <p class="banner no-account">{{ 'batches.noAccount' | translate }}</p>
          } @else {
            <form [formGroup]="form" (ngSubmit)="create()">
              <div class="row">
                <mat-form-field appearance="outline" class="flex-1">
                  <mat-label>{{ 'batches.payUntil' | translate }}</mat-label>
                  <input matInput type="date" formControlName="payUntilDate" class="pay-until" />
                  <mat-hint>{{ 'batches.payUntilHint' | translate }}</mat-hint>
                </mat-form-field>
                <mat-form-field appearance="outline" class="flex-1">
                  <mat-label>{{ 'batches.executionDate' | translate }}</mat-label>
                  <input matInput type="date" formControlName="executionDate" class="execution-date" />
                  <mat-hint>{{ 'batches.executionDateHint' | translate }}</mat-hint>
                </mat-form-field>
                <mat-form-field appearance="outline" class="flex-1">
                  <mat-label>{{ 'batches.bankAccount' | translate }}</mat-label>
                  <mat-select formControlName="organizationBankAccountId" class="bank-account">
                    @for (a of accounts(); track a.organizationBankAccountId) {
                      <mat-option [value]="a.organizationBankAccountId">{{ a.iban }} — {{ a.accountHolder }}</mat-option>
                    }
                  </mat-select>
                </mat-form-field>
              </div>
              <div class="actions">
                <span></span>
                <button mat-raised-button color="primary" type="submit" class="create-btn" [disabled]="creating() || form.invalid">
                  <mat-icon>playlist_add</mat-icon> {{ 'batches.create' | translate }}
                </button>
              </div>
            </form>
          }
        </mat-card-content>
      </mat-card>
    }

    @if (loading()) {
      <div class="loading"><mat-spinner diameter="40"></mat-spinner></div>
    } @else {
      <div class="table-container section-card">
        <table mat-table [dataSource]="batches()" class="full-width batch-table">
          <ng-container matColumnDef="createdAt">
            <th mat-header-cell *matHeaderCellDef>{{ 'common.date' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="cell-nowrap">{{ row.createdAt | date:'dd-MM-yyyy' }}</td>
          </ng-container>
          <ng-container matColumnDef="payUntil">
            <th mat-header-cell *matHeaderCellDef>{{ 'batches.payUntil' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="cell-nowrap">{{ row.payUntilDate | date:'dd-MM-yyyy' }}</td>
          </ng-container>
          <ng-container matColumnDef="execution">
            <th mat-header-cell *matHeaderCellDef>{{ 'batches.executionDate' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="cell-nowrap">{{ row.executionDate | date:'dd-MM-yyyy' }}</td>
          </ng-container>
          <ng-container matColumnDef="count">
            <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'batches.transfers' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="cell-num">{{ row.paymentCount }}</td>
          </ng-container>
          <ng-container matColumnDef="total">
            <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'common.total' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="cell-num">{{ row.totalAmount | money }}</td>
          </ng-container>
          <ng-container matColumnDef="status">
            <th mat-header-cell *matHeaderCellDef>{{ 'common.status' | translate }}</th>
            <td mat-cell *matCellDef="let row">
              <span class="badge {{ badge(row.status) }}">{{ 'batches.statuses.' + row.status | translate }}</span>
            </td>
          </ng-container>
          <ng-container matColumnDef="actions" stickyEnd>
            <th mat-header-cell *matHeaderCellDef class="actions-header">{{ 'common.actions' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="actions-cell">
              <app-row-actions [canView]="canView()" [canEdit]="canEdit(row)"
                               (view)="view(row)" (edit)="open(row.paymentBatchId)">
                @if (canCancel(row)) {
                  <button type="button" mat-icon-button class="action-cancel act-delete"
                          [matTooltip]="'batches.cancelRun' | translate" [attr.aria-label]="'batches.cancelRun' | translate"
                          (click)="cancel(row)" [disabled]="busy()">
                    <mat-icon>block</mat-icon>
                  </button>
                }
              </app-row-actions>
            </td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="columns"></tr>
          <tr mat-row *matRowDef="let row; columns: columns" class="batch-row"></tr>
          <tr class="mat-row" *matNoDataRow>
            <td class="mat-cell" [attr.colspan]="columns.length">
              <app-empty-state icon="account_balance" [message]="'batches.empty' | translate" />
            </td>
          </tr>
        </table>
      </div>
    }
  `,
  styles: [`
    .intro { color: var(--ui-text-muted); margin: 0 0 12px; }
    .banner { padding: 8px 12px; border-radius: 6px; background: color-mix(in srgb, var(--act-send) 15%, #fff); }
    .actions { display: flex; justify-content: space-between; margin-top: 8px; }
  `],
})
export class PaymentBatchListComponent implements OnInit {
  private service = inject(PaymentBatchService);
  private bankService = inject(BankService);
  private auth = inject(AuthService);
  private router = inject(Router);
  private fb = inject(FormBuilder);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);
  private confirmService = inject(ConfirmService);
  payViaRds = inject(PayViaRdsService);

  readonly columns = ['createdAt', 'payUntil', 'execution', 'count', 'total', 'status', 'actions'];
  loading = signal(true);
  creating = signal(false);
  busy = signal(false);
  batches = signal<PaymentBatchListItem[]>([]);
  accounts = signal<OrganizationBankAccount[]>([]);
  canCreate = computed(() => !!this.auth.currentUser() && this.auth.hasAuthority('SUPPLIER_PAYMENT_CREATE'));
  canView = computed(() => !!this.auth.currentUser() && this.auth.hasAuthority('SUPPLIER_PAYMENT_READ'));

  form = this.fb.group({
    payUntilDate: this.fb.nonNullable.control(today(), Validators.required),
    executionDate: this.fb.control<string | null>(null),
    organizationBankAccountId: this.fb.control<string | null>(null, Validators.required),
  });

  ngOnInit() {
    forkJoin({
      batches: this.service.getAll(),
      accounts: this.bankService.getAccounts().pipe(catchError(() => of([] as OrganizationBankAccount[]))),
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ batches, accounts }) => {
        this.batches.set(batches);
        this.accounts.set(accounts);
        const def = accounts.find((a) => a.isDefault) ?? accounts[0];
        if (def) this.form.controls.organizationBankAccountId.setValue(def.organizationBankAccountId);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.snackBar.open(this.translate.instant('batches.loadError'), this.translate.instant('common.close'), { duration: 5000 });
      },
    });
  }

  create() {
    if (this.form.invalid) return;
    const v = this.form.getRawValue();
    this.creating.set(true);
    this.service.create({
      payUntilDate: v.payUntilDate,
      executionDate: v.executionDate || null,
      organizationBankAccountId: v.organizationBankAccountId,
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (batch) => {
        this.creating.set(false);
        this.router.navigate(['/payment-batches', batch.paymentBatchId]);
      },
      error: (err) => {
        this.creating.set(false);
        this.snackBar.open(err?.error?.message ?? this.translate.instant('common.saveError'),
          this.translate.instant('common.close'), { duration: 7000 });
      },
    });
  }

  /** Bewerken (termijnen eruit halen) kan alleen bij een concept; zelfde regel als in de betaalrun zelf. */
  canEdit(batch: PaymentBatchListItem): boolean {
    return batch.status === 'draft' && this.canCreate();
  }

  /** Annuleren kan tot het betaalbestand is gemaakt. */
  canCancel(batch: PaymentBatchListItem): boolean {
    return (batch.status === 'draft' || batch.status === 'approved') && this.canCreate();
  }

  /** Inzien: de betaalrun alleen-lezen (geen knoppen die iets wijzigen). */
  view(batch: PaymentBatchListItem) {
    this.router.navigate(['/payment-batches', batch.paymentBatchId], { queryParams: { readonly: 'true' } });
  }

  async cancel(batch: PaymentBatchListItem) {
    if (!await this.confirmService.confirm(this.translate.instant('batches.cancelConfirm'))) return;
    this.busy.set(true);
    this.service.cancel(batch.paymentBatchId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (updated) => {
        this.busy.set(false);
        this.batches.update((list) => list.map((b) =>
          b.paymentBatchId === batch.paymentBatchId ? { ...b, status: updated.status } : b));
        this.snackBar.open(this.translate.instant('batches.cancelled'), this.translate.instant('common.close'), { duration: 3000 });
      },
      error: (err) => {
        this.busy.set(false);
        this.snackBar.open(err?.error?.message ?? this.translate.instant('common.saveError'),
          this.translate.instant('common.close'), { duration: 7000 });
      },
    });
  }

  open(id: string) {
    this.router.navigate(['/payment-batches', id]);
  }

  badge(status: PaymentBatchStatus): string {
    return batchStatusBadge(status);
  }
}
