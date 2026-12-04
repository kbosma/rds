import { Component, DestroyRef, OnInit, computed, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Observable } from 'rxjs';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { SupplierBank } from '../../shared/models';
import { BankService } from '../purchase-invoices/bank.service';

/**
 * Bankgegevens van een leverancier (§11.3): het IBAN wijzigen vraagt een telefonische controle bij de leverancier en
 * goedkeuring door een tweede persoon (of, als er maar één is, een wachttijd en een melding). Lezen met SUPPLIER_READ,
 * wijzigen en goedkeuren met SUPPLIER_BANK_UPDATE.
 */
@Component({
  selector: 'app-supplier-bank-card',
  standalone: true,
  imports: [
    DatePipe, ReactiveFormsModule, MatCardModule, MatFormFieldModule, MatInputModule, MatCheckboxModule, MatButtonModule,
    MatIconModule, MatSnackBarModule, TranslatePipe,
  ],
  template: `
    <mat-card class="detail-card section-card bank-card">
      <mat-card-header>
        <mat-card-title>{{ 'bank.title' | translate }}</mat-card-title>
        @if (canUpdate() && !editing() && !bank()?.pendingChange) {
          <button mat-stroked-button class="act-update card-header-btn change-iban-btn" (click)="startEdit()">
            <mat-icon>edit</mat-icon> {{ (bank()?.iban ? 'bank.change' : 'bank.add') | translate }}
          </button>
        }
      </mat-card-header>
      <mat-card-content>
        @if (bank(); as b) {
          @if (b.nonEuro) {
            <p class="banner banner-info non-euro-note">{{ 'bank.nonEuroNote' | translate }}</p>
          }
          @if (b.iban) {
            <div class="current">
              <span class="iban">{{ b.iban }}</span>
              @if (b.bic) { <span class="muted">BIC {{ b.bic }}</span> }
              <span>{{ b.accountHolderName }}</span>
              @if (b.waiting) {
                <span class="badge badge-warning waiting-badge">
                  {{ 'bank.waiting' | translate }} {{ b.effectiveFrom | date:'dd-MM-yyyy HH:mm' }}
                </span>
              }
            </div>
          } @else {
            <p class="muted no-iban">{{ 'bank.noIban' | translate }}</p>
          }

          @if (b.pendingChange; as c) {
            <div class="pending">
              <p class="pending-title"><mat-icon>hourglass_top</mat-icon> {{ 'bank.pendingTitle' | translate }}</p>
              <p>{{ c.oldIban ?? '—' }} → <strong class="pending-iban">{{ c.newIban }}</strong> ({{ c.newAccountHolder }})</p>
              <p class="muted small">{{ 'bank.phoneVerifiedAt' | translate }} {{ c.phoneVerifiedAt | date:'dd-MM-yyyy HH:mm' }}</p>
              @if (canUpdate()) {
                @if (isMine(c.phoneVerifiedBy)) {
                  <p class="muted small own-change">{{ 'bank.otherPersonApproves' | translate }}</p>
                }
                <div class="actions">
                  <button mat-stroked-button class="act-delete reject-change-btn" (click)="reject(c.supplierBankChangeId)" [disabled]="busy()">
                    {{ 'bank.reject' | translate }}
                  </button>
                  @if (!isMine(c.phoneVerifiedBy)) {
                    <button mat-raised-button color="primary" class="approve-change-btn" (click)="approve(c.supplierBankChangeId)" [disabled]="busy()">
                      <mat-icon>check</mat-icon> {{ 'bank.approve' | translate }}
                    </button>
                  }
                </div>
              }
            </div>
          }

          @if (editing()) {
            <form [formGroup]="form" class="change-form" (ngSubmit)="save()">
              <div class="row">
                <mat-form-field appearance="outline" class="flex-2">
                  <mat-label>IBAN</mat-label>
                  <input matInput formControlName="iban" class="iban-input" autocomplete="off" />
                </mat-form-field>
                <mat-form-field appearance="outline" class="flex-1">
                  <mat-label>{{ 'bank.bic' | translate }}</mat-label>
                  <input matInput formControlName="bic" class="bic-input" autocomplete="off" />
                </mat-form-field>
              </div>
              <mat-form-field appearance="outline" class="full-width">
                <mat-label>{{ 'bank.accountHolder' | translate }}</mat-label>
                <input matInput formControlName="accountHolderName" class="holder-input" />
              </mat-form-field>
              <mat-checkbox formControlName="phoneVerified" class="phone-verified">{{ 'bank.phoneVerified' | translate }}</mat-checkbox>
              <p class="muted small">{{ (b.secondPersonNeeded ? 'bank.secondPersonHint' : 'bank.singlePersonHint') | translate }}</p>
              <div class="actions">
                <button mat-button type="button" (click)="editing.set(false)">{{ 'common.cancel' | translate }}</button>
                <button mat-raised-button color="primary" type="submit" class="save-iban-btn"
                        [disabled]="busy() || form.invalid || !form.controls.phoneVerified.value">
                  <mat-icon>save</mat-icon> {{ 'common.save' | translate }}
                </button>
              </div>
            </form>
          }

          @if (history().length > 0) {
            <details class="history">
              <summary>{{ 'bank.history' | translate }} ({{ history().length }})</summary>
              <table class="simple-table history-table">
                <tbody>
                  @for (h of history(); track h.supplierBankChangeId) {
                    <tr>
                      <td class="cell-nowrap">{{ (h.approvedAt ?? h.phoneVerifiedAt) | date:'dd-MM-yyyy' }}</td>
                      <td>{{ h.oldIban ?? '—' }} → {{ h.newIban }}</td>
                      <td>{{ 'bank.statuses.' + h.status | translate }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            </details>
          }
        }
      </mat-card-content>
    </mat-card>
  `,
  styles: [`
    .current { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 16px; }
    .iban { font-family: monospace; font-size: 15px; }
    .muted { color: var(--ui-text-muted); }
    .small { font-size: 12px; }
    .banner { padding: 8px 12px; border-radius: 6px; margin: 0 0 8px; }
    .banner-info { background: color-mix(in srgb, var(--act-info) 12%, #fff); }
    .pending { margin-top: 12px; padding: 8px 12px; border-radius: 8px; background: color-mix(in srgb, var(--act-send) 12%, #fff); }
    .pending p { margin: 4px 0; }
    .pending-title { display: flex; align-items: center; gap: 6px; font-weight: 500; }
    .change-form { margin-top: 12px; }
    .flex-2 { flex: 2; min-width: 0; }
    .full-width { width: 100%; }
    .actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 8px; }
    .history { margin-top: 12px; }
    .simple-table { width: 100%; border-collapse: collapse; font-size: 13px; margin-top: 6px; }
    .simple-table td { padding: 4px 8px; border-bottom: 1px solid #f0f0f0; }
  `],
})
export class SupplierBankCardComponent implements OnInit {
  private bankService = inject(BankService);
  private auth = inject(AuthService);
  private fb = inject(FormBuilder);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);

  readonly supplierId = input.required<string>();
  readonly readOnly = input(false);

  bank = signal<SupplierBank | null>(null);
  editing = signal(false);
  busy = signal(false);
  canUpdate = computed(() => !this.readOnly() && this.auth.hasAuthority('SUPPLIER_BANK_UPDATE'));
  history = computed(() => (this.bank()?.history ?? []).filter((h) => h.status !== 'pending'));

  form = this.fb.nonNullable.group({
    iban: ['', [Validators.required, Validators.maxLength(42)]],
    bic: ['', Validators.maxLength(11)],
    accountHolderName: ['', [Validators.required, Validators.maxLength(70)]],
    phoneVerified: [false],
  });

  ngOnInit() {
    this.bankService.getSupplierBank(this.supplierId()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (b) => this.bank.set(b),
    });
  }

  isMine(accountId: string | null): boolean {
    return !!accountId && accountId === this.auth.currentUser()?.accountId;
  }

  startEdit() {
    const b = this.bank();
    this.form.reset({ iban: '', bic: '', accountHolderName: b?.accountHolderName ?? '', phoneVerified: false });
    this.editing.set(true);
  }

  save() {
    if (this.form.invalid) return;
    const v = this.form.getRawValue();
    this.run(this.bankService.requestChange(this.supplierId(), {
      iban: v.iban.trim(), bic: v.bic.trim() || null, accountHolderName: v.accountHolderName.trim(), phoneVerified: v.phoneVerified,
    }), 'bank.saved', () => this.editing.set(false));
  }

  approve(changeId: string) {
    this.run(this.bankService.approveChange(changeId), 'bank.approved');
  }

  reject(changeId: string) {
    this.run(this.bankService.rejectChange(changeId), 'bank.rejected');
  }

  private run(request: Observable<SupplierBank>, messageKey: string, after?: () => void) {
    this.busy.set(true);
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (b) => {
        this.busy.set(false);
        this.bank.set(b);
        after?.();
        this.snackBar.open(this.translate.instant(messageKey), this.translate.instant('common.close'), { duration: 3000 });
      },
      error: (err) => {
        this.busy.set(false);
        this.snackBar.open(err?.error?.message ?? this.translate.instant('common.saveError'),
          this.translate.instant('common.close'), { duration: 7000 });
      },
    });
  }
}
