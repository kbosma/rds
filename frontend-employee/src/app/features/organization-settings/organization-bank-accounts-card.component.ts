import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { ConfirmService } from '../../shared/services/confirm.service';
import { OrganizationBankAccount } from '../../shared/models';
import { BankService } from '../purchase-invoices/bank.service';

/** De eigen betaalrekening(en) waarvan de betaalrun betaalt (§7.5, §13.5). Er is altijd precies één standaard. */
@Component({
  selector: 'app-organization-bank-accounts-card',
  standalone: true,
  imports: [
    ReactiveFormsModule, MatCardModule, MatFormFieldModule, MatInputModule, MatCheckboxModule, MatButtonModule,
    MatIconModule, MatSnackBarModule, TranslatePipe,
  ],
  template: `
    <mat-card class="detail-card section-card bank-accounts-card">
      <mat-card-header>
        <mat-card-title>{{ 'orgSettings.bankAccountsTitle' | translate }}</mat-card-title>
        @if (canUpdate() && !editingId()) {
          <button mat-stroked-button class="act-create card-header-btn add-account-btn" (click)="startEdit(null)">
            <mat-icon>add</mat-icon> {{ 'common.add' | translate }}
          </button>
        }
      </mat-card-header>
      <mat-card-content>
        <p class="intro">{{ 'orgSettings.bankAccountsIntro' | translate }}</p>
        @for (a of accounts(); track a.organizationBankAccountId) {
          <div class="list-item account-item">
            <div class="item-info">
              <span class="iban">{{ a.iban }}
                @if (a.isDefault) { <span class="badge badge-success default-badge">{{ 'orgSettings.defaultAccount' | translate }}</span> }
              </span>
              <span class="muted">{{ a.accountHolder }}@if (a.bic) { · BIC {{ a.bic }} }</span>
            </div>
            @if (canUpdate()) {
              <div class="item-actions">
                <button mat-icon-button class="act-update edit-account-btn" (click)="startEdit(a)" [attr.aria-label]="'common.edit' | translate"><mat-icon>edit</mat-icon></button>
                <button mat-icon-button class="act-delete delete-account-btn" (click)="remove(a)" [attr.aria-label]="'common.delete' | translate"><mat-icon>delete</mat-icon></button>
              </div>
            }
          </div>
        } @empty {
          <p class="muted no-accounts">{{ 'orgSettings.noBankAccounts' | translate }}</p>
        }

        @if (editingId()) {
          <form [formGroup]="form" class="account-form" (ngSubmit)="save()">
            <div class="row">
              <mat-form-field appearance="outline" class="flex-2">
                <mat-label>IBAN</mat-label>
                <input matInput formControlName="iban" class="account-iban" autocomplete="off" />
              </mat-form-field>
              <mat-form-field appearance="outline" class="flex-1">
                <mat-label>{{ 'bank.bic' | translate }}</mat-label>
                <input matInput formControlName="bic" class="account-bic" autocomplete="off" />
              </mat-form-field>
            </div>
            <mat-form-field appearance="outline" class="full-width">
              <mat-label>{{ 'bank.accountHolder' | translate }}</mat-label>
              <input matInput formControlName="accountHolder" class="account-holder" />
            </mat-form-field>
            <mat-checkbox formControlName="isDefault" class="account-default">{{ 'orgSettings.makeDefault' | translate }}</mat-checkbox>
            <div class="actions">
              <button mat-button type="button" (click)="editingId.set(null)">{{ 'common.cancel' | translate }}</button>
              <button mat-raised-button color="primary" type="submit" class="save-account-btn" [disabled]="busy() || form.invalid">
                <mat-icon>save</mat-icon> {{ 'common.save' | translate }}
              </button>
            </div>
          </form>
        }
      </mat-card-content>
    </mat-card>
  `,
  styles: [`
    .intro { color: var(--ui-text-muted); margin: 0 0 12px; }
    .muted { color: var(--ui-text-muted); }
    .list-item { display: flex; justify-content: space-between; align-items: center; border: 1px solid #e0e0e0; border-radius: 8px; padding: 8px 16px; margin-bottom: 8px; }
    .item-info { display: flex; flex-direction: column; gap: 2px; }
    .iban { font-family: monospace; font-size: 14px; }
    .badge { margin-left: 8px; font-family: inherit; }
    .flex-2 { flex: 2; min-width: 0; }
    .full-width { width: 100%; }
    .account-form { margin-top: 12px; }
    .actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 8px; }
  `],
})
export class OrganizationBankAccountsCardComponent implements OnInit {
  private bankService = inject(BankService);
  private auth = inject(AuthService);
  private confirmService = inject(ConfirmService);
  private fb = inject(FormBuilder);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);

  accounts = signal<OrganizationBankAccount[]>([]);
  /** 'new' bij toevoegen, anders het id van de rekening die gewijzigd wordt. */
  editingId = signal<string | null>(null);
  busy = signal(false);
  canUpdate = computed(() => !!this.auth.currentUser() && this.auth.hasAuthority('ORGANIZATION_SETTINGS_UPDATE'));

  form = this.fb.nonNullable.group({
    iban: ['', [Validators.required, Validators.maxLength(42)]],
    bic: ['', Validators.maxLength(11)],
    accountHolder: ['', [Validators.required, Validators.maxLength(70)]],
    isDefault: [false],
  });

  ngOnInit() {
    this.load();
  }

  startEdit(account: OrganizationBankAccount | null) {
    this.form.reset({
      iban: account?.iban ?? '',
      bic: account?.bic ?? '',
      accountHolder: account?.accountHolder ?? '',
      isDefault: account?.isDefault ?? this.accounts().length === 0,
    });
    this.editingId.set(account?.organizationBankAccountId ?? 'new');
  }

  save() {
    if (this.form.invalid) return;
    const v = this.form.getRawValue();
    const id = this.editingId();
    const body: OrganizationBankAccount = {
      organizationBankAccountId: null, iban: v.iban.trim(), bic: v.bic.trim() || null, accountHolder: v.accountHolder.trim(),
      isDefault: v.isDefault,
    };
    const request = id === 'new' ? this.bankService.createAccount(body) : this.bankService.updateAccount(id!, body);
    this.busy.set(true);
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.busy.set(false);
        this.editingId.set(null);
        this.notify('orgSettings.bankAccountSaved');
        this.load();
      },
      error: (err) => this.fail(err),
    });
  }

  async remove(account: OrganizationBankAccount) {
    if (!await this.confirmService.confirmDelete(this.translate.instant('common.deleteConfirmItem', { name: account.iban }))) return;
    this.bankService.deleteAccount(account.organizationBankAccountId!).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.notify('common.deleted');
        this.load();
      },
      error: (err) => this.fail(err),
    });
  }

  private load() {
    this.bankService.getAccounts().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (a) => this.accounts.set(a),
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
