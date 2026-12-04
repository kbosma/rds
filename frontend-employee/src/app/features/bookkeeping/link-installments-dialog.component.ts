import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { BankTransaction, LinkableInstallment, Supplier } from '../../shared/models';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { DIALOG_FORM_FIELDS } from '../../shared/utils/dialog-form-fields';
import { SupplierService } from '../suppliers/supplier.service';
import { BankStatementService } from './bank-statement.service';

export interface LinkInstallmentsDialogData {
  transaction: BankTransaction;
}

/** In centen rekenen, zodat optellen van bedragen geen afrondingsfouten geeft. */
const cents = (amount: number) => Math.round(amount * 100);

/**
 * Een afschrijving koppelen aan termijnen van een leverancier (§9): vink aan tot het bedrag op is. Het laatste termijn
 * mag deels worden betaald. Handig als de organisatie zelf betaalt (zonder betaalrun) of de bank het kenmerk kwijt is.
 * Een bijschrijving van een leverancier werkt net zo met tegoeden: de leverancier betaalt terug.
 */
@Component({
  selector: 'app-link-installments-dialog',
  standalone: true,
  providers: [DIALOG_FORM_FIELDS],
  imports: [
    DatePipe, FormsModule, MatDialogModule, MatFormFieldModule, MatSelectModule, MatCheckboxModule, MatButtonModule,
    MatIconModule, MatProgressSpinnerModule, MatSnackBarModule, TranslatePipe, MoneyPipe,
  ],
  template: `
    <h2 mat-dialog-title>{{ (credit ? 'bankStatements.linkCredits' : 'bankStatements.linkTitle') | translate }}</h2>
    <mat-dialog-content>
      <p class="hint">
        {{ data.transaction.bookingDate | date:'dd-MM-yyyy' }} · <strong>{{ amount | money }}</strong>
        · {{ data.transaction.counterpartyName ?? '' }} {{ data.transaction.description ?? '' }}
      </p>
      <mat-form-field appearance="outline" class="full-width">
        <mat-label>{{ 'bankStatements.supplier' | translate }}</mat-label>
        <mat-select class="supplier-select" [ngModel]="supplierId()" (ngModelChange)="selectSupplier($event)">
          @for (s of suppliers(); track s.supplierId) {
            <mat-option [value]="s.supplierId">{{ s.name }}</mat-option>
          }
        </mat-select>
      </mat-form-field>

      @if (loading()) {
        <div class="loading"><mat-spinner diameter="32"></mat-spinner></div>
      } @else if (supplierId()) {
        <table class="simple-table installments-table">
          <thead><tr>
            <th></th>
            <th>{{ 'invoices.booking' | translate }}</th>
            <th>{{ 'common.description' | translate }}</th>
            <th>{{ 'purchase.dueDate' | translate }}</th>
            <th class="cell-num">{{ 'bankStatements.open' | translate }}</th>
          </tr></thead>
          <tbody>
            @for (i of installments(); track i.bookingCostInstallmentId) {
              <tr class="installment-row">
                <td><mat-checkbox [checked]="isChosen(i)" (change)="toggle(i)" class="installment-check"></mat-checkbox></td>
                <td class="cell-nowrap">{{ i.bookingNumber ?? '—' }}</td>
                <td>{{ i.description }} · {{ 'purchase.kinds.' + i.kind | translate }}
                  @if (i.supplierReference) { <span class="muted">({{ i.supplierReference }})</span> }
                  @if (!i.released) { <span class="muted small">· {{ 'bankStatements.notReleased' | translate }}</span> }
                </td>
                <td class="cell-nowrap">{{ i.dueDate | date:'dd-MM-yyyy' }}</td>
                <td class="cell-num">{{ i.payable | money }}</td>
              </tr>
            } @empty {
              <tr><td colspan="5" class="muted no-installments">{{ (credit ? 'bankStatements.noCredits' : 'bankStatements.noInstallments') | translate }}</td></tr>
            }
          </tbody>
        </table>
        <p class="tally" [class.ok]="remaining() === 0 && chosen().length > 0">
          {{ 'bankStatements.tally' | translate: { chosen: (chosenTotal() | money), amount: (amount | money) } }}
          @if (remaining() > 0 && chosen().length > 0) { — {{ 'bankStatements.remaining' | translate: { rest: (remaining() / 100 | money) } }} }
          @if (remaining() < 0) { — {{ (credit ? 'bankStatements.lastPartlyCredit' : 'bankStatements.lastPartly') | translate }} }
        </p>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'common.cancel' | translate }}</button>
      <button mat-raised-button color="primary" class="confirm-link-btn" (click)="link()" [disabled]="!canLink() || busy()">
        <mat-icon>link</mat-icon> {{ 'bankStatements.link' | translate }}
      </button>
    </mat-dialog-actions>
  `,
  styles: [`
    .hint { margin: 0 0 12px; }
    .full-width { width: 100%; }
    .muted { color: var(--ui-text-muted); }
    .small { font-size: 12px; }
    .simple-table { width: 100%; border-collapse: collapse; font-size: 13px; }
    .simple-table th, .simple-table td { padding: 4px 8px; border-bottom: 1px solid #eee; text-align: left; }
    .simple-table .cell-num { text-align: right; }
    .simple-table tbody tr:nth-child(even) { background: #fafafa; }
    .tally { margin: 12px 0 0; font-weight: 500; }
    .tally.ok { color: var(--act-create); }
  `],
})
export class LinkInstallmentsDialogComponent implements OnInit {
  readonly data: LinkInstallmentsDialogData = inject(MAT_DIALOG_DATA);
  private dialogRef = inject(MatDialogRef<LinkInstallmentsDialogComponent>);
  private service = inject(BankStatementService);
  private supplierService = inject(SupplierService);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);

  /** Wat er betaald is (positief), of bij een bijschrijving wat er terugkomt (negatief). */
  readonly amount = -this.data.transaction.amount;
  readonly credit = this.data.transaction.amount > 0;
  suppliers = signal<Supplier[]>([]);
  supplierId = signal<string | null>(this.data.transaction.supplierId);
  installments = signal<LinkableInstallment[]>([]);
  /** Aangevinkt, in de volgorde van aanvinken: zo wordt het bedrag verdeeld. */
  chosen = signal<string[]>([]);
  loading = signal(false);
  busy = signal(false);

  /** Het aangevinkte bedrag in centen, zonder teken (tegoeden zijn negatief). */
  private chosenCents = computed(() => this.installments()
    .filter((i) => this.chosen().includes(i.bookingCostInstallmentId))
    .reduce((sum, i) => sum + Math.abs(cents(i.payable)), 0));
  chosenTotal = computed(() => (this.credit ? -1 : 1) * this.chosenCents() / 100);
  /** Wat er van de regel nog over is, in centen; negatief = het laatste termijn wordt deels betaald. */
  remaining = computed(() => Math.abs(cents(this.amount)) - this.chosenCents());
  /** Het bedrag moet opgaan, en zonder het laatst aangevinkte termijn mag het nog niet op zijn. */
  canLink = computed(() => {
    const chosen = this.chosen();
    if (chosen.length === 0 || this.remaining() > 0) return false;
    const last = this.installments().find((i) => i.bookingCostInstallmentId === chosen[chosen.length - 1]);
    return !!last && this.remaining() + Math.abs(cents(last.payable)) > 0;
  });

  ngOnInit() {
    this.supplierService.getAll().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (list) => this.suppliers.set([...list].sort((a, b) => a.name.localeCompare(b.name))),
    });
    if (this.supplierId()) this.loadInstallments();
  }

  selectSupplier(id: string) {
    this.supplierId.set(id);
    this.chosen.set([]);
    this.loadInstallments();
  }

  isChosen(i: LinkableInstallment): boolean {
    return this.chosen().includes(i.bookingCostInstallmentId);
  }

  toggle(i: LinkableInstallment) {
    const id = i.bookingCostInstallmentId;
    this.chosen.update((list) => list.includes(id) ? list.filter((x) => x !== id) : [...list, id]);
  }

  link() {
    this.busy.set(true);
    this.service.link(this.data.transaction.bankTransactionId, { installmentIds: this.chosen() })
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => this.dialogRef.close(true),
        error: (err) => {
          this.busy.set(false);
          this.snackBar.open(err?.error?.message ?? this.translate.instant('common.saveError'),
            this.translate.instant('common.close'), { duration: 7000 });
        },
      });
  }

  private loadInstallments() {
    const id = this.supplierId();
    if (!id) return;
    this.loading.set(true);
    this.service.linkable(this.data.transaction.bankTransactionId, id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (list) => {
        this.installments.set(list);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
