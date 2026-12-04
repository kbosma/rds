import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { DatePipe } from '@angular/common';
import { MatTableModule } from '@angular/material/table';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { EmptyStateComponent } from '../../shared/components/empty-state.component';
import { RowActionsComponent } from '../../shared/components/row-actions.component';
import { ConfirmService } from '../../shared/services/confirm.service';
import { deleteErrorKey } from '../../shared/utils/delete-error';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { PURCHASE_INVOICE_STATUSES, PurchaseInvoiceListItem, PurchaseInvoiceStatus } from '../../shared/models';
import { PurchaseInvoiceService } from './purchase-invoice.service';
import { invoiceStatusBadge } from './invoice-status';

/** Inkoopfacturen (§6, §16): lijst met filter op status; per regel inzien, bewerken en verwijderen. */
@Component({
  selector: 'app-purchase-invoice-list',
  standalone: true,
  imports: [
    DatePipe, MatTableModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, MatIconModule,
    MatProgressSpinnerModule, MatSnackBarModule, TranslatePipe, EmptyStateComponent, MoneyPipe, RowActionsComponent,
  ],
  template: `
    <div class="page-header">
      <h1>{{ 'invoices.title' | translate }}</h1>
      @if (canCreate()) {
        <button mat-raised-button color="primary" class="new-btn" (click)="open('new')">
          <mat-icon>add</mat-icon> {{ 'invoices.new' | translate }}
        </button>
      }
    </div>
    <p class="intro">{{ 'invoices.intro' | translate }}</p>

    <div class="filters">
      <mat-form-field appearance="outline" class="filter-field">
        <mat-label>{{ 'common.search' | translate }}</mat-label>
        <mat-icon matPrefix>search</mat-icon>
        <input matInput class="search-input" [value]="search()" (input)="search.set($any($event.target).value)"
               [placeholder]="'invoices.searchPlaceholder' | translate" />
      </mat-form-field>
      <mat-form-field appearance="outline" class="status-field">
        <mat-label>{{ 'common.status' | translate }}</mat-label>
        <mat-select class="status-filter" [value]="status()" (selectionChange)="setStatus($event.value)">
          <mat-option [value]="null">{{ 'invoices.allStatuses' | translate }}</mat-option>
          @for (s of statuses; track s) {
            <mat-option [value]="s">{{ 'invoices.statuses.' + s | translate }}</mat-option>
          }
        </mat-select>
      </mat-form-field>
    </div>

    @if (loading()) {
      <div class="loading"><mat-spinner diameter="40"></mat-spinner></div>
    } @else {
      <div class="table-container">
        <table mat-table [dataSource]="visible()" class="full-width invoice-table">
          <ng-container matColumnDef="invoiceDate">
            <th mat-header-cell *matHeaderCellDef>{{ 'invoices.invoiceDate' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="cell-nowrap">{{ row.invoiceDate | date:'dd-MM-yyyy' }}</td>
          </ng-container>
          <ng-container matColumnDef="supplier">
            <th mat-header-cell *matHeaderCellDef>{{ 'purchase.supplier' | translate }}</th>
            <td mat-cell *matCellDef="let row">{{ row.supplierName }}</td>
          </ng-container>
          <ng-container matColumnDef="invoiceNumber">
            <th mat-header-cell *matHeaderCellDef>{{ 'invoices.invoiceNumber' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="cell-nowrap">
              {{ row.invoiceNumber }}
              @if (row.fileName) { <mat-icon class="file-icon" [title]="row.fileName">attach_file</mat-icon> }
            </td>
          </ng-container>
          <ng-container matColumnDef="totalAmount">
            <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'invoices.totalAmount' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="cell-num">{{ row.totalAmount | money }}</td>
          </ng-container>
          <ng-container matColumnDef="status">
            <th mat-header-cell *matHeaderCellDef>{{ 'common.status' | translate }}</th>
            <td mat-cell *matCellDef="let row">
              <span class="badge {{ badge(row.status) }}">{{ 'invoices.statuses.' + row.status | translate }}</span>
            </td>
          </ng-container>
          <ng-container matColumnDef="actions" stickyEnd>
            <th mat-header-cell *matHeaderCellDef class="actions-header">{{ 'common.actions' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="actions-cell">
              <app-row-actions [canView]="canView()" [canEdit]="canChange(row)" [canDelete]="canChange(row)"
                               (view)="view(row)" (edit)="open(row.purchaseInvoiceId)" (remove)="remove(row)" />
            </td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="columns"></tr>
          <tr mat-row *matRowDef="let row; columns: columns" class="invoice-row"></tr>
          <tr class="mat-row" *matNoDataRow>
            <td class="mat-cell" [attr.colspan]="columns.length">
              <app-empty-state icon="receipt_long" [filtered]="invoices().length > 0"
                               [message]="'invoices.empty' | translate" />
            </td>
          </tr>
        </table>
      </div>
    }
  `,
  styles: [`
    .intro { color: var(--ui-text-muted); margin: 0 0 12px; }
    .filters { display: flex; gap: 12px; flex-wrap: wrap; }
    .filter-field { flex: 1; min-width: 240px; }
    .status-field { width: 220px; }
    .file-icon { font-size: 16px; width: 16px; height: 16px; vertical-align: middle; color: var(--ui-text-muted); }
  `],
})
export class PurchaseInvoiceListComponent implements OnInit {
  private service = inject(PurchaseInvoiceService);
  private auth = inject(AuthService);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);
  private confirmService = inject(ConfirmService);

  readonly statuses = PURCHASE_INVOICE_STATUSES;
  readonly columns = ['invoiceDate', 'supplier', 'invoiceNumber', 'totalAmount', 'status', 'actions'];

  loading = signal(true);
  invoices = signal<PurchaseInvoiceListItem[]>([]);
  status = signal<PurchaseInvoiceStatus | null>(null);
  search = signal('');
  canCreate = computed(() => !!this.auth.currentUser() && this.auth.hasAuthority('PURCHASE_INVOICE_CREATE'));
  canView = computed(() => !!this.auth.currentUser() && this.auth.hasAuthority('PURCHASE_INVOICE_READ'));
  private canUpdate = computed(() => !!this.auth.currentUser() && this.auth.hasAuthority('PURCHASE_INVOICE_UPDATE'));

  visible = computed(() => {
    const q = this.search().trim().toLowerCase();
    if (!q) return this.invoices();
    return this.invoices().filter((i) =>
      i.supplierName.toLowerCase().includes(q) || i.invoiceNumber.toLowerCase().includes(q));
  });

  ngOnInit() {
    this.load();
  }

  setStatus(status: PurchaseInvoiceStatus | null) {
    this.status.set(status);
    this.load();
  }

  open(id: string) {
    this.router.navigate(['/purchase-invoices', id]);
  }

  /** Bewerken en verwijderen kan tot de factuur is goedgekeurd (zelfde regel als in de factuur zelf). */
  canChange(invoice: PurchaseInvoiceListItem): boolean {
    return invoice.status !== 'approved' && this.canUpdate();
  }

  /** Inzien: de factuur alleen-lezen (geen knoppen die iets wijzigen). */
  view(invoice: PurchaseInvoiceListItem) {
    this.router.navigate(['/purchase-invoices', invoice.purchaseInvoiceId], { queryParams: { readonly: 'true' } });
  }

  async remove(invoice: PurchaseInvoiceListItem) {
    const ok = await this.confirmService.confirmDelete(
      this.translate.instant('invoices.deleteConfirm', { number: invoice.invoiceNumber }));
    if (!ok) return;
    this.service.delete(invoice.purchaseInvoiceId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.invoices.update((list) => list.filter((i) => i.purchaseInvoiceId !== invoice.purchaseInvoiceId));
        this.snackBar.open(this.translate.instant('common.deleted'), this.translate.instant('common.close'), { duration: 3000 });
      },
      error: (err) => this.snackBar.open(err?.error?.message ?? this.translate.instant(deleteErrorKey(err)),
        this.translate.instant('common.close'), { duration: 6000 }),
    });
  }

  badge(status: PurchaseInvoiceStatus): string {
    return invoiceStatusBadge(status);
  }

  private load() {
    this.loading.set(true);
    this.service.getAll(this.status()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (invoices) => {
        this.invoices.set(invoices);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.snackBar.open(this.translate.instant('invoices.loadError'), this.translate.instant('common.close'), { duration: 5000 });
      },
    });
  }
}
