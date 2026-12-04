import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { Router } from '@angular/router';
import { Observable } from 'rxjs';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTabsModule } from '@angular/material/tabs';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { EmptyStateComponent } from '../../shared/components/empty-state.component';
import { RowActionsComponent } from '../../shared/components/row-actions.component';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { BankStatementResult, BankTransaction, LinkSuggestion } from '../../shared/models';
import { BankStatementService } from './bank-statement.service';
import { LinkInstallmentsDialogComponent, LinkInstallmentsDialogData } from './link-installments-dialog.component';

/**
 * Bankafschrift (§9): een camt.053 inlezen. Overboekingen uit een betaalrun worden via hun betaalkenmerk vanzelf op
 * betaald gezet; wat RDS niet herkent, staat bij "nog te koppelen" met voorstellen. Lezen met SUPPLIER_PAYMENT_READ,
 * inlezen en koppelen met SUPPLIER_PAYMENT_CREATE.
 */
@Component({
  selector: 'app-bank-statement',
  standalone: true,
  imports: [
    DatePipe, MatCardModule, MatButtonModule, MatIconModule, MatTabsModule, MatCheckboxModule,
    MatDialogModule, MatProgressSpinnerModule, MatSnackBarModule, MatTooltipModule, TranslatePipe, EmptyStateComponent, MoneyPipe,
    RowActionsComponent,
  ],
  template: `
    <div class="page-header">
      <h1>{{ 'bankStatements.title' | translate }}</h1>
      @if (canLink()) {
        <button mat-raised-button color="primary" class="upload-btn" (click)="fileInput.click()" [disabled]="uploading()">
          <mat-icon>upload_file</mat-icon> {{ 'bankStatements.upload' | translate }}
        </button>
        <input #fileInput type="file" accept=".xml,application/xml,text/xml" hidden class="file-input"
               (change)="upload(fileInput.files); fileInput.value = ''" />
      }
    </div>
    <p class="intro">{{ 'bankStatements.intro' | translate }}</p>

    @if (result(); as r) {
      <mat-card class="detail-card result-card">
        <mat-card-content>
          <p class="result-title"><mat-icon>task_alt</mat-icon> {{ 'bankStatements.resultTitle' | translate: { file: r.fileName ?? '' } }}</p>
          <ul class="result-list">
            <li class="result-paid">{{ 'bankStatements.resultPaid' | translate: { count: r.paid } }}</li>
            @if (r.confirmed > 0) {
              <li class="result-confirmed">{{ 'bankStatements.resultConfirmed' | translate: { count: r.confirmed } }}</li>
            }
            @if (r.reversed > 0) {
              <li class="result-reversed warn">{{ 'bankStatements.resultReversed' | translate: { count: r.reversed, suppliers: r.reversedSuppliers.join(', ') } }}</li>
            }
            <li class="result-to-link">{{ 'bankStatements.resultToLink' | translate: { count: r.toLink } }}</li>
            @if (r.alreadyImported > 0) {
              <li class="muted">{{ 'bankStatements.resultAlready' | translate: { count: r.alreadyImported } }}</li>
            }
            @if (r.skipped > 0) {
              <li class="muted">{{ 'bankStatements.resultSkipped' | translate: { count: r.skipped } }}</li>
            }
          </ul>
        </mat-card-content>
      </mat-card>
    }

    <mat-tab-group class="tabs" (selectedIndexChange)="tabChanged($event)">
      <mat-tab [label]="('bankStatements.toLink' | translate) + ' (' + openCount() + ')'">
        <div class="tab-body">
          <mat-checkbox class="show-ignored" [checked]="showIgnored()" (change)="toggleIgnored($event.checked)">
            {{ 'bankStatements.showIgnored' | translate }}
          </mat-checkbox>
          @if (loading()) {
            <div class="loading"><mat-spinner diameter="40"></mat-spinner></div>
          } @else {
            @for (t of open(); track t.bankTransactionId) {
              <mat-card class="section-card transaction-card" [class.ignored]="t.ignored">
                <mat-card-content>
                  <div class="tx-head">
                    <span class="cell-nowrap">{{ t.bookingDate | date:'dd-MM-yyyy' }}</span>
                    <strong class="tx-amount" [class.negative]="t.amount < 0">{{ t.amount | money }}</strong>
                    <span class="tx-party">{{ t.counterpartyName ?? ('bankStatements.unknownParty' | translate) }}
                      @if (t.counterpartyIban) { <span class="muted small">{{ t.counterpartyIban }}</span> }
                    </span>
                    @if (t.supplierName) {
                      <span class="badge badge-info supplier-badge">{{ 'bankStatements.recognised' | translate: { name: t.supplierName } }}</span>
                    }
                    @if (t.ignored) { <span class="badge badge-neutral">{{ 'bankStatements.ignored' | translate }}</span> }
                  </div>
                  @if (t.description) { <p class="tx-description muted">{{ t.description }}</p> }

                  @if (!t.ignored && t.suggestions.length > 0) {
                    <div class="suggestions">
                      <span class="label">{{ 'bankStatements.suggestions' | translate }}</span>
                      @for (s of t.suggestions; track $index) {
                        <div class="suggestion">
                          <span class="suggestion-text">{{ suggestionText(s) }}</span>
                          @if (canLink()) {
                            <button mat-stroked-button class="act-create use-suggestion-btn" (click)="useSuggestion(t, s)" [disabled]="busy()">
                              <mat-icon>link</mat-icon> {{ 'bankStatements.link' | translate }}
                            </button>
                          }
                        </div>
                      }
                    </div>
                  }

                  @if (canLink()) {
                    <div class="actions">
                      @if (t.ignored) {
                        <button mat-button class="unignore-btn" (click)="ignore(t, false)" [disabled]="busy()">
                          <mat-icon>undo</mat-icon> {{ 'bankStatements.unignore' | translate }}
                        </button>
                      } @else {
                        <button mat-button class="ignore-btn" (click)="ignore(t, true)" [disabled]="busy()">
                          <mat-icon>visibility_off</mat-icon> {{ 'bankStatements.ignore' | translate }}
                        </button>
                        <button mat-stroked-button class="act-update link-installments-btn" (click)="linkInstallments(t)" [disabled]="busy()">
                          <mat-icon>checklist</mat-icon>
                          {{ (t.amount < 0 ? 'bankStatements.linkInstallments' : 'bankStatements.linkCredits') | translate }}
                        </button>
                      }
                    </div>
                  }
                </mat-card-content>
              </mat-card>
            } @empty {
              <app-empty-state icon="task_alt" [message]="'bankStatements.nothingToLink' | translate" />
            }
          }
        </div>
      </mat-tab>

      <mat-tab [label]="'bankStatements.handled' | translate">
        <div class="tab-body">
          <table class="simple-table handled-table">
            <thead><tr>
              <th>{{ 'common.date' | translate }}</th>
              <th class="cell-num">{{ 'common.amount' | translate }}</th>
              <th>{{ 'bankStatements.counterparty' | translate }}</th>
              <th>{{ 'bankStatements.how' | translate }}</th>
              <th class="actions-header">{{ 'common.actions' | translate }}</th>
            </tr></thead>
            <tbody>
              @for (t of handled(); track t.bankTransactionId) {
                <tr class="handled-row">
                  <td class="cell-nowrap">{{ t.bookingDate | date:'dd-MM-yyyy' }}</td>
                  <td class="cell-num">{{ t.amount | money }}</td>
                  <td>{{ t.supplierName ?? t.counterpartyName }}
                    @if (t.description) { <div class="muted small">{{ t.description }}</div> }
                  </td>
                  <td>{{ (t.ignored ? 'bankStatements.ignored' : 'bankStatements.matchTypes.' + t.matchType) | translate }}</td>
                  <td class="actions-cell">
                    <app-row-actions>
                      @if (t.paymentBatchId) {
                        <button type="button" mat-icon-button class="to-run-btn act-info"
                                [matTooltip]="'bankStatements.toRun' | translate" [attr.aria-label]="'bankStatements.toRun' | translate"
                                (click)="viewRun(t)">
                          <mat-icon>visibility</mat-icon>
                        </button>
                      }
                      @if (canLink() && t.ignored) {
                        <button type="button" mat-icon-button class="unignore-btn act-update"
                                [matTooltip]="'bankStatements.unignore' | translate" [attr.aria-label]="'bankStatements.unignore' | translate"
                                (click)="ignore(t, false)" [disabled]="busy()">
                          <mat-icon>undo</mat-icon>
                        </button>
                      }
                      @if (canLink() && t.matchType && t.matchType !== 'reversal') {
                        <button type="button" mat-icon-button class="unlink-btn act-delete"
                                [matTooltip]="'bankStatements.unlink' | translate" [attr.aria-label]="'bankStatements.unlink' | translate"
                                (click)="unlink(t)" [disabled]="busy()">
                          <mat-icon>link_off</mat-icon>
                        </button>
                      }
                    </app-row-actions>
                  </td>
                </tr>
              } @empty {
                <tr><td colspan="5"><app-empty-state icon="account_balance" [message]="'bankStatements.nothingHandled' | translate" /></td></tr>
              }
            </tbody>
          </table>
        </div>
      </mat-tab>
    </mat-tab-group>
  `,
  styles: [`
    .page-header { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
    .intro { color: var(--ui-text-muted); margin: 0 0 12px; }
    .muted { color: var(--ui-text-muted); }
    .small { font-size: 12px; }
    .result-title { display: flex; align-items: center; gap: 6px; font-weight: 500; margin: 0 0 4px; }
    .result-list { margin: 0; padding-left: 24px; }
    .warn { color: var(--act-delete); font-weight: 500; }
    .tab-body { padding: 12px 0; }
    .show-ignored { display: block; margin-bottom: 8px; }
    .transaction-card { margin-bottom: 12px; }
    .transaction-card.ignored { opacity: 0.7; }
    .tx-head { display: flex; flex-wrap: wrap; align-items: baseline; gap: 8px 16px; }
    .tx-amount { font-size: 16px; }
    .tx-amount.negative { color: var(--act-delete); }
    .tx-party { display: flex; flex-direction: column; }
    .tx-description { margin: 6px 0 0; }
    .suggestions { margin-top: 10px; padding: 8px 12px; border-radius: 8px; background: color-mix(in srgb, var(--act-info) 10%, #fff); }
    .suggestions .label { font-weight: 500; display: block; margin-bottom: 4px; }
    .suggestion { display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 2px 0; }
    .actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 8px; }
    .simple-table { width: 100%; border-collapse: collapse; font-size: 13px; }
    .simple-table th, .simple-table td { padding: 6px 8px; border-bottom: 1px solid #eee; text-align: left; vertical-align: top; }
    .simple-table .cell-num { text-align: right; }
    .simple-table th.actions-header { text-align: right; }
    .simple-table tbody tr:nth-child(even) { background: #fafafa; }
  `],
})
export class BankStatementComponent implements OnInit {
  private service = inject(BankStatementService);
  private auth = inject(AuthService);
  private dialog = inject(MatDialog);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);
  private router = inject(Router);

  loading = signal(true);
  uploading = signal(false);
  busy = signal(false);
  showIgnored = signal(false);
  open = signal<BankTransaction[]>([]);
  handled = signal<BankTransaction[]>([]);
  result = signal<BankStatementResult | null>(null);
  openCount = computed(() => this.open().filter((t) => !t.ignored).length);
  canLink = computed(() => !!this.auth.currentUser() && this.auth.hasAuthority('SUPPLIER_PAYMENT_CREATE'));

  ngOnInit() {
    this.loadOpen();
  }

  tabChanged(index: number) {
    if (index === 1) this.loadHandled();
  }

  toggleIgnored(checked: boolean) {
    this.showIgnored.set(checked);
    this.loadOpen();
  }

  upload(files: FileList | null) {
    const file = files?.item(0);
    if (!file) return;
    this.uploading.set(true);
    this.service.upload(file).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (r) => {
        this.uploading.set(false);
        this.result.set(r);
        this.loadOpen();
        this.loadHandled();
      },
      error: (err) => {
        this.uploading.set(false);
        this.notify(err?.error?.message ?? this.translate.instant('bankStatements.uploadError'), 8000);
      },
    });
  }

  suggestionText(s: LinkSuggestion): string {
    return s.kind === 'payment'
      ? this.translate.instant('bankStatements.suggestionPayment', { name: s.supplierName, date: this.day(s.executionDate) })
      : this.translate.instant('bankStatements.suggestionInvoice', { name: s.supplierName, number: s.invoiceNumber });
  }

  useSuggestion(t: BankTransaction, s: LinkSuggestion) {
    this.run(this.service.link(t.bankTransactionId, s.kind === 'payment'
      ? { supplierPaymentId: s.supplierPaymentId }
      : { installmentIds: s.installmentIds }), 'bankStatements.linked');
  }

  linkInstallments(t: BankTransaction) {
    const data: LinkInstallmentsDialogData = { transaction: t };
    this.dialog.open(LinkInstallmentsDialogComponent, { data, width: '760px', maxWidth: '95vw' })
      .afterClosed().pipe(takeUntilDestroyed(this.destroyRef)).subscribe((linked) => {
        if (linked) {
          this.notify(this.translate.instant('bankStatements.linked'));
          this.loadOpen();
        }
      });
  }

  ignore(t: BankTransaction, ignored: boolean) {
    this.run(this.service.ignore(t.bankTransactionId, ignored), ignored ? 'bankStatements.ignoredDone' : 'bankStatements.unignoredDone');
  }

  /** De betaalrun waaruit deze overboeking kwam, alleen-lezen. */
  viewRun(t: BankTransaction) {
    this.router.navigate(['/payment-batches', t.paymentBatchId], { queryParams: { readonly: 'true' } });
  }

  unlink(t: BankTransaction) {
    this.run(this.service.unlink(t.bankTransactionId), 'bankStatements.unlinked');
  }

  private run(request: Observable<BankTransaction>, messageKey: string) {
    this.busy.set(true);
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.busy.set(false);
        this.notify(this.translate.instant(messageKey));
        this.loadOpen();
        this.loadHandled();
      },
      error: (err) => {
        this.busy.set(false);
        this.notify(err?.error?.message ?? this.translate.instant('common.saveError'), 7000);
      },
    });
  }

  private loadOpen() {
    this.service.getOpen(this.showIgnored()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (list) => {
        this.open.set(list);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.notify(this.translate.instant('bankStatements.loadError'), 5000);
      },
    });
  }

  private loadHandled() {
    this.service.getHandled().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (list) => this.handled.set(list),
    });
  }

  private day(iso: string | null): string {
    if (!iso) return '';
    const [y, m, d] = iso.split('-');
    return `${d}-${m}-${y}`;
  }

  private notify(message: string, duration = 3000) {
    this.snackBar.open(message, this.translate.instant('common.close'), { duration });
  }
}
