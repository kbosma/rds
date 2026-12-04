import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { forkJoin } from 'rxjs';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { DocumentTemplateService } from '../document-templates/document-template.service';
import { EmailTemplateService } from '../email-templates/email-template.service';
import { OrganizationSettingsService } from './organization-settings.service';
import { DocumentTemplate, EmailTemplate } from '../../shared/models';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { OrganizationBankAccountsCardComponent } from './organization-bank-accounts-card.component';
import { PayViaRdsService } from './pay-via-rds.service';

/** Het voorschot moet eerder vervallen (meer weken voor vertrek) dan het restant. */
function weeksOrder(group: AbstractControl): ValidationErrors | null {
  const deposit = group.get('depositWeeksBeforeDeparture')?.value;
  const balance = group.get('balanceWeeksBeforeDeparture')?.value;
  return deposit != null && balance != null && deposit <= balance ? { weeksOrder: true } : null;
}

/**
 * Organisatie-instellingen: de keuzes die het systeem nodig heeft om zelf iets te doen. Nu: welke Word-template de
 * offerte is en welke e-mailtemplate de offerte begeleidt, en het betalingsschema (voorschot, termijnen, betaalmail). Een MANAGER wijzigt ze; wie alleen mag lezen ziet ze.
 */
@Component({
  selector: 'app-organization-settings',
  standalone: true,
  imports: [
    ReactiveFormsModule, DatePipe, MatCardModule, MatFormFieldModule, MatSelectModule, MatInputModule, MatButtonModule, MatIconModule,
    MatProgressSpinnerModule, MatSnackBarModule, TranslatePipe, MatCheckboxModule, OrganizationBankAccountsCardComponent,
  ],
  template: `
    <h1 class="page-title">{{ 'orgSettings.title' | translate }}</h1>

    @if (loading()) {
      <div class="loading"><mat-spinner diameter="40"></mat-spinner></div>
    } @else {
      <form [formGroup]="form" (ngSubmit)="save()" [class.readonly-view]="form.disabled">
        <mat-card class="detail-card">
          <mat-card-header>
            <mat-card-title>{{ 'orgSettings.quoteTitle' | translate }}</mat-card-title>
          </mat-card-header>
          <mat-card-content>
            <p class="intro">{{ 'orgSettings.quoteIntro' | translate }}</p>
            <mat-form-field appearance="outline" class="full-width">
              <mat-label>{{ 'orgSettings.quoteDocumentTemplate' | translate }}</mat-label>
              <mat-select formControlName="quoteDocumentTemplateId" class="quote-document-template">
                <mat-option [value]="null">{{ 'orgSettings.none' | translate }}</mat-option>
                @for (t of documentTemplates(); track t.documentTemplateId) {
                  <mat-option [value]="t.documentTemplateId">{{ t.name }}</mat-option>
                }
              </mat-select>
              <mat-hint>{{ 'orgSettings.quoteDocumentHint' | translate }}</mat-hint>
            </mat-form-field>

            <mat-form-field appearance="outline" class="full-width">
              <mat-label>{{ 'orgSettings.quoteEmailTemplate' | translate }}</mat-label>
              <mat-select formControlName="quoteEmailTemplateId" class="quote-email-template">
                <mat-option [value]="null">{{ 'orgSettings.none' | translate }}</mat-option>
                @for (t of emailTemplates(); track t.emailTemplateId) {
                  <mat-option [value]="t.emailTemplateId">{{ t.name }}</mat-option>
                }
              </mat-select>
              <mat-hint>{{ 'orgSettings.quoteEmailHint' | translate }}</mat-hint>
            </mat-form-field>
          </mat-card-content>
        </mat-card>

        <mat-card class="detail-card section-card payments-card">
          <mat-card-header>
            <mat-card-title>{{ 'orgSettings.paymentsTitle' | translate }}</mat-card-title>
          </mat-card-header>
          <mat-card-content>
            <p class="intro">{{ 'orgSettings.paymentsIntro' | translate }}</p>
            <div class="row">
              <mat-form-field appearance="outline" class="flex-1">
                <mat-label>{{ 'orgSettings.depositPercentage' | translate }}</mat-label>
                <input matInput type="number" min="1" max="100" formControlName="depositPercentage" class="deposit-percentage" />
                <span matTextSuffix>%</span>
              </mat-form-field>
              <mat-form-field appearance="outline" class="flex-1">
                <mat-label>{{ 'orgSettings.depositWeeks' | translate }}</mat-label>
                <input matInput type="number" min="1" formControlName="depositWeeksBeforeDeparture" class="deposit-weeks" />
              </mat-form-field>
              <mat-form-field appearance="outline" class="flex-1">
                <mat-label>{{ 'orgSettings.balanceWeeks' | translate }}</mat-label>
                <input matInput type="number" min="0" formControlName="balanceWeeksBeforeDeparture" class="balance-weeks" />
              </mat-form-field>
            </div>
            @if (form.hasError('weeksOrder')) {
              <p class="form-error weeks-order-error">{{ 'orgSettings.weeksOrder' | translate }}</p>
            }

            <mat-form-field appearance="outline" subscriptSizing="dynamic" class="full-width">
              <mat-label>{{ 'orgSettings.paymentEmailTemplate' | translate }}</mat-label>
              <mat-select formControlName="paymentEmailTemplateId" class="payment-email-template">
                <mat-option [value]="null">{{ 'orgSettings.none' | translate }}</mat-option>
                @for (t of emailTemplates(); track t.emailTemplateId) {
                  <mat-option [value]="t.emailTemplateId">{{ t.name }}</mat-option>
                }
              </mat-select>
              <mat-hint>{{ 'orgSettings.paymentEmailHint' | translate }}</mat-hint>
            </mat-form-field>

          </mat-card-content>
        </mat-card>

        <mat-card class="detail-card section-card purchase-card">
          <mat-card-header>
            <mat-card-title>{{ 'orgSettings.purchaseTitle' | translate }}</mat-card-title>
          </mat-card-header>
          <mat-card-content>
            <mat-checkbox formControlName="payViaRds" class="pay-via-rds">{{ 'orgSettings.payViaRds' | translate }}</mat-checkbox>
            <p class="intro pay-via-rds-hint">{{ 'orgSettings.payViaRdsHint' | translate }}</p>
          </mat-card-content>
        </mat-card>

        <mat-card class="detail-card section-card portal-card">
          <mat-card-header>
            <mat-card-title>{{ 'orgSettings.portalTitle' | translate }}</mat-card-title>
          </mat-card-header>
          <mat-card-content>
            <p class="intro">{{ 'orgSettings.portalIntro' | translate }}</p>
            <mat-form-field appearance="outline" class="dietary-days-field">
              <mat-label>{{ 'orgSettings.dietaryChangeDays' | translate }}</mat-label>
              <input matInput type="number" min="0" max="365" formControlName="dietaryChangeDaysBeforeDeparture" class="dietary-change-days" />
              <span matTextSuffix>{{ 'orgSettings.daysBeforeDeparture' | translate }}</span>
              <mat-hint>{{ 'orgSettings.dietaryChangeDaysHint' | translate }}</mat-hint>
              @if (form.controls.dietaryChangeDaysBeforeDeparture.invalid) {
                <mat-error>{{ 'orgSettings.dietaryChangeDaysRange' | translate }}</mat-error>
              }
            </mat-form-field>

            <div class="actions">
              <span class="hint">
                @if (!canUpdate()) {
                  <span class="read-only-note">{{ 'orgSettings.readOnly' | translate }}</span>
                } @else if (modifiedAt()) {
                  <span class="modified">{{ 'orgSettings.modifiedAt' | translate }} {{ modifiedAt() | date:'dd-MM-yyyy HH:mm' }}</span>
                }
              </span>
              @if (canUpdate()) {
                <button mat-raised-button color="primary" class="save-btn" type="submit"
                        [disabled]="saving() || form.pristine || form.invalid">
                  @if (saving()) {
                    <mat-spinner diameter="20"></mat-spinner>
                  } @else {
                    <ng-container><mat-icon>save</mat-icon> {{ 'common.save' | translate }}</ng-container>
                  }
                </button>
              }
            </div>
          </mat-card-content>
        </mat-card>
      </form>
      @if (form.controls.payViaRds.value) {
        <app-organization-bank-accounts-card />
      }
    }
  `,
  styles: [`
    .dietary-days-field { width: 100%; max-width: 420px; }
    .intro { color: var(--ui-text-muted); margin: 0 0 16px; }
    .form-error { color: var(--act-delete); font-size: 12px; margin: 0 0 12px; }
    .actions { justify-content: space-between; }
    .hint { font-size: 12px; color: var(--ui-text-muted); }
  `],
})
export class OrganizationSettingsComponent implements OnInit {
  private settingsService = inject(OrganizationSettingsService);
  private documentTemplateService = inject(DocumentTemplateService);
  private emailTemplateService = inject(EmailTemplateService);
  private authService = inject(AuthService);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);
  private fb = inject(FormBuilder);
  private payViaRds = inject(PayViaRdsService);

  loading = signal(true);
  saving = signal(false);
  documentTemplates = signal<DocumentTemplate[]>([]);
  emailTemplates = signal<EmailTemplate[]>([]);
  modifiedAt = signal<string | null>(null);
  canUpdate = computed(() => !!this.authService.currentUser() && this.authService.hasAuthority('ORGANIZATION_SETTINGS_UPDATE'));

  form = this.fb.group({
    quoteDocumentTemplateId: this.fb.control<string | null>(null),
    quoteEmailTemplateId: this.fb.control<string | null>(null),
    depositPercentage: this.fb.nonNullable.control(30, [Validators.required, Validators.min(1), Validators.max(100)]),
    depositWeeksBeforeDeparture: this.fb.nonNullable.control(12, [Validators.required, Validators.min(1)]),
    balanceWeeksBeforeDeparture: this.fb.nonNullable.control(6, [Validators.required, Validators.min(0)]),
    dietaryChangeDaysBeforeDeparture: this.fb.nonNullable.control(14, [Validators.required, Validators.min(0), Validators.max(365)]),
    paymentEmailTemplateId: this.fb.control<string | null>(null),
    payViaRds: this.fb.nonNullable.control(true),
  }, { validators: weeksOrder });

  ngOnInit() {
    if (!this.canUpdate()) {
      this.form.disable();
    }
    forkJoin({
      settings: this.settingsService.getMine(),
      documentTemplates: this.documentTemplateService.getAll(),
      emailTemplates: this.emailTemplateService.getAll(),
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ settings, documentTemplates, emailTemplates }) => {
        this.documentTemplates.set(documentTemplates);
        this.emailTemplates.set(emailTemplates);
        this.form.reset({
          quoteDocumentTemplateId: settings.quoteDocumentTemplateId,
          quoteEmailTemplateId: settings.quoteEmailTemplateId,
          depositPercentage: settings.depositPercentage,
          depositWeeksBeforeDeparture: settings.depositWeeksBeforeDeparture,
          balanceWeeksBeforeDeparture: settings.balanceWeeksBeforeDeparture,
          dietaryChangeDaysBeforeDeparture: settings.dietaryChangeDaysBeforeDeparture,
          paymentEmailTemplateId: settings.paymentEmailTemplateId,
          payViaRds: settings.payViaRds !== false,
        });
        this.modifiedAt.set(settings.modifiedAt);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.notify('orgSettings.loadError', 5000);
      },
    });
  }

  save() {
    if (!this.canUpdate() || this.form.invalid) return;
    this.saving.set(true);
    this.settingsService.updateMine(this.form.getRawValue())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (saved) => {
          this.saving.set(false);
          this.form.markAsPristine();
          this.modifiedAt.set(saved.modifiedAt);
          this.payViaRds.set(saved.payViaRds !== false);
          this.notify('orgSettings.saved', 3000);
        },
        error: () => {
          this.saving.set(false);
          this.notify('orgSettings.saveError', 5000);
        },
      });
  }

  private notify(key: string, duration: number) {
    this.snackBar.open(this.translate.instant(key), this.translate.instant('common.close'), { duration });
  }
}
