import { Component, DestroyRef, OnInit, computed, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormArray, FormBuilder, FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { PurchaseService } from './purchase.service';
import { PAYMENT_ANCHORS, PaymentAnchor, SupplierPaymentRule } from '../../shared/models';

type RuleForm = FormGroup<{
  percentage: FormControl<number | null>;
  anchor: FormControl<PaymentAnchor>;
  offsetDays: FormControl<number>;
}>;

/**
 * Het betaalschema van een leverancier (§5.1 voorstel leveranciersbetalingen): een lijstje regels als "30% — 14 dagen
 * na bevestiging, rest — 30 dagen vóór aankomst". Leeg = de vaste regel: 100%, 30 dagen na factuurdatum (§5.2).
 * Wijzigen met SUPPLIER_UPDATE.
 */
@Component({
  selector: 'app-supplier-payment-schedule-card',
  standalone: true,
  imports: [
    ReactiveFormsModule, MatCardModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule,
    MatIconModule, MatSnackBarModule, TranslatePipe,
  ],
  template: `
    <mat-card class="detail-card section-card schedule-card">
      <mat-card-header>
        <mat-card-title>{{ 'purchase.schedule.title' | translate }}</mat-card-title>
      </mat-card-header>
      <mat-card-content>
        <p class="hint">{{ 'purchase.schedule.intro' | translate }}</p>
        @if (rules.length === 0) {
          <p class="muted empty">{{ 'purchase.schedule.empty' | translate }}</p>
        }
        <form [formGroup]="form">
          <div formArrayName="rules">
            @for (rule of rules.controls; track $index; let i = $index; let last = $last) {
              <div class="row rule" [formGroupName]="i">
                <mat-form-field appearance="outline" class="flex-1">
                  <mat-label>{{ 'purchase.schedule.percentage' | translate }}</mat-label>
                  <input matInput type="number" min="0" max="100" step="0.01" formControlName="percentage"
                         [placeholder]="last ? ('purchase.schedule.rest' | translate) : ''" />
                  <span matTextSuffix>%</span>
                </mat-form-field>
                <mat-form-field appearance="outline" class="flex-2">
                  <mat-label>{{ 'purchase.schedule.anchor' | translate }}</mat-label>
                  <mat-select formControlName="anchor">
                    @for (a of anchors; track a) {
                      <mat-option [value]="a">{{ 'purchase.schedule.anchors.' + a | translate }}</mat-option>
                    }
                  </mat-select>
                </mat-form-field>
                <mat-form-field appearance="outline" class="flex-1">
                  <mat-label>{{ 'purchase.schedule.offsetDays' | translate }}</mat-label>
                  <input matInput type="number" step="1" formControlName="offsetDays" />
                </mat-form-field>
                @if (canEdit()) {
                  <button mat-icon-button type="button" class="act-delete remove-rule-btn" (click)="removeRule(i)"
                          [attr.aria-label]="'common.delete' | translate"><mat-icon>delete</mat-icon></button>
                }
              </div>
            }
          </div>
        </form>
        @if (rules.length > 0) {
          <p class="hint rules-hint">{{ 'purchase.schedule.restHint' | translate }} {{ 'purchase.schedule.offsetHint' | translate }}</p>
        }
        @if (canEdit()) {
          <div class="actions">
            <button mat-stroked-button type="button" class="act-create add-rule-btn" (click)="addRule()" [disabled]="rules.length >= 6">
              <mat-icon>add</mat-icon> {{ 'purchase.schedule.addRule' | translate }}
            </button>
            <button mat-raised-button color="primary" type="button" class="save-schedule-btn" (click)="save()"
                    [disabled]="saving() || form.invalid || form.pristine">
              <mat-icon>save</mat-icon> {{ 'common.save' | translate }}
            </button>
          </div>
        }
      </mat-card-content>
    </mat-card>
  `,
  styles: [`
    .hint { color: var(--ui-text-muted); font-size: 13px; margin: 0 0 12px; }
    .muted { color: var(--ui-text-muted); }
    .empty { margin: 0 0 12px; }
    .rule { align-items: center; }
    .rules-hint { margin-top: -8px; }
    .flex-2 { flex: 2; min-width: 0; }
    .actions { display: flex; justify-content: space-between; gap: 12px; margin-top: 8px; }
  `],
})
export class SupplierPaymentScheduleCardComponent implements OnInit {
  private fb = inject(FormBuilder);
  private purchaseService = inject(PurchaseService);
  private authService = inject(AuthService);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);

  readonly supplierId = input.required<string>();
  /** Alleen inzien (bijv. geopend vanuit het inzien-icoon in de lijst). */
  readonly readOnly = input(false);

  readonly anchors = PAYMENT_ANCHORS;
  canEdit = computed(() => !this.readOnly() && this.authService.hasAuthority('SUPPLIER_UPDATE'));
  saving = signal(false);

  form = this.fb.group({ rules: this.fb.array<RuleForm>([]) });

  get rules(): FormArray<RuleForm> {
    return this.form.controls.rules;
  }

  ngOnInit() {
    this.purchaseService.getPaymentRules(this.supplierId()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (rules) => this.setRules(rules),
      error: () => this.setRules([]),
    });
  }

  addRule() {
    this.rules.push(this.ruleForm({ percentage: null, anchor: 'confirmation', offsetDays: 0 }));
    this.form.markAsDirty();
  }

  removeRule(index: number) {
    this.rules.removeAt(index);
    this.form.markAsDirty();
  }

  save() {
    if (this.form.invalid) return;
    this.saving.set(true);
    const rules: SupplierPaymentRule[] = this.rules.getRawValue().map((r) => ({
      percentage: r.percentage === null || (r.percentage as unknown) === '' ? null : Number(r.percentage),
      anchor: r.anchor,
      offsetDays: Number(r.offsetDays ?? 0),
    }));
    this.purchaseService.savePaymentRules(this.supplierId(), rules).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (saved) => {
        this.saving.set(false);
        this.setRules(saved);
        this.snackBar.open(this.translate.instant('purchase.schedule.saved'), this.translate.instant('common.close'), { duration: 3000 });
      },
      error: (err) => {
        this.saving.set(false);
        const message = err?.status === 400 ? this.translate.instant('purchase.schedule.invalid')
          : this.translate.instant('common.saveError');
        this.snackBar.open(err?.error?.message ?? message, this.translate.instant('common.close'), { duration: 6000 });
      },
    });
  }

  private setRules(rules: SupplierPaymentRule[]) {
    this.rules.clear();
    rules.forEach((r) => this.rules.push(this.ruleForm(r)));
    if (!this.canEdit()) this.form.disable();
    this.form.markAsPristine();
  }

  private ruleForm(rule: SupplierPaymentRule): RuleForm {
    return this.fb.group({
      percentage: this.fb.control<number | null>(rule.percentage, [Validators.min(0.01), Validators.max(100)]),
      anchor: this.fb.nonNullable.control<PaymentAnchor>(rule.anchor, Validators.required),
      offsetDays: this.fb.nonNullable.control<number>(rule.offsetDays, [Validators.required, Validators.min(-730), Validators.max(730)]),
    });
  }
}
