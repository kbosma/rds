import { Component, DestroyRef, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { Observable, Subject, debounceTime, switchMap, of, catchError } from 'rxjs';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthService } from '../../core/auth/auth.service';
import { ConfirmService } from '../../shared/services/confirm.service';
import { MoneyPipe } from '../../shared/pipes/money.pipe';
import { SupplierService } from '../suppliers/supplier.service';
import { BookingService } from '../bookings/booking.service';
import {
  Booking, COST_CATEGORIES, CostCategory, InvoiceNewCost, OpenCost, PurchaseInvoice, PurchaseInvoiceSave, Supplier,
} from '../../shared/models';
import { PurchaseInvoiceService } from './purchase-invoice.service';
import { invoiceStatusBadge } from './invoice-status';

/** Eén regel op de factuur: een aangevinkte inkooppost of een losse regel waaruit een nieuwe post ontstaat (§6.6). */
export interface LineDraft {
  key: string;
  bookingCostId: string | null;
  newCost: InvoiceNewCost | null;
  bookingId: string | null;
  bookingNumber: string | null;
  label: string;
  names: string | null;
  date: string | null;
  agreed: number | null;
  amount: number;
  /** Deelfactuur (bijv. een voorschot): er volgt nog een factuur voor deze post. */
  partial: boolean;
}

const CENT = 0.005;

/** "yyyy-MM-dd" van een datum, in lokale tijd. */
function isoDate(d: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

function shiftMonths(iso: string, months: number, endOfMonth: boolean): string {
  const [y, m] = iso.split('-').map(Number);
  return isoDate(endOfMonth ? new Date(y, m - 1 + months + 1, 0) : new Date(y, m - 1 + months, 1));
}

/**
 * Een inkoopfactuur invoeren door aan te vinken (§6.2): kop van de factuur, de pdf naast de lijst, de verwachte posten
 * van de leverancier met zoekveld en periode, een lopende telling en losse regels. Daarna controleren, klaar voor
 * goedkeuring, goedkeuren of afkeuren (§6.3).
 */
@Component({
  selector: 'app-purchase-invoice-editor',
  standalone: true,
  imports: [
    ReactiveFormsModule, RouterLink, DatePipe, MatCardModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    MatAutocompleteModule, MatCheckboxModule, MatButtonModule, MatIconModule, MatProgressSpinnerModule,
    MatSnackBarModule, TranslatePipe, MoneyPipe,
  ],
  template: `
    <a routerLink="/purchase-invoices" class="back-link">
      <mat-icon>arrow_back</mat-icon> {{ 'invoices.back' | translate }}
    </a>
    <h1 class="page-title">
      @if (invoice(); as inv) {
        {{ 'invoices.invoice' | translate }} {{ inv.invoiceNumber }} — {{ inv.supplierName }}
        <span class="badge {{ badge() }} status-badge">{{ 'invoices.statuses.' + inv.status | translate }}</span>
      } @else {
        {{ 'invoices.new' | translate }}
      }
    </h1>

    @if (loading()) {
      <div class="loading"><mat-spinner diameter="40"></mat-spinner></div>
    } @else {
      <div class="editor" [class.with-file]="!!fileUrl()">
        <div class="main">
          @if (invoice()?.status === 'rejected') {
            <p class="banner banner-danger rejected-banner">
              {{ 'invoices.rejectedOn' | translate }} {{ invoice()!.approvedAt | date:'dd-MM-yyyy' }}@if (invoice()!.rejectionReason) {: {{ invoice()!.rejectionReason }}}
            </p>
          }

          <!-- Stap 1: de kop -->
          <mat-card class="section-card header-card">
            <mat-card-header><mat-card-title>{{ 'invoices.step1' | translate }}</mat-card-title></mat-card-header>
            <mat-card-content>
              <form [formGroup]="form" [class.readonly-view]="!editable()">
                <div class="row">
                  <mat-form-field appearance="outline" class="flex-2">
                    <mat-label>{{ 'purchase.supplier' | translate }}</mat-label>
                    <mat-select formControlName="supplierId" class="supplier-select" (selectionChange)="supplierChanged()">
                      @for (s of suppliers(); track s.supplierId) {
                        <mat-option [value]="s.supplierId">{{ s.name }}</mat-option>
                      }
                    </mat-select>
                  </mat-form-field>
                  <mat-form-field appearance="outline" class="flex-1">
                    <mat-label>{{ 'invoices.invoiceNumber' | translate }}</mat-label>
                    <input matInput formControlName="invoiceNumber" class="invoice-number" />
                  </mat-form-field>
                </div>
                <div class="row">
                  <mat-form-field appearance="outline" class="flex-1">
                    <mat-label>{{ 'invoices.invoiceDate' | translate }}</mat-label>
                    <input matInput type="date" formControlName="invoiceDate" class="invoice-date" (change)="invoiceDateChanged()" />
                  </mat-form-field>
                  <mat-form-field appearance="outline" class="flex-1">
                    <mat-label>{{ 'invoices.dueDate' | translate }}</mat-label>
                    <input matInput type="date" formControlName="dueDate" class="due-date" />
                  </mat-form-field>
                  <mat-form-field appearance="outline" class="flex-1">
                    <mat-label>{{ 'invoices.totalAmount' | translate }}</mat-label>
                    <span matTextPrefix>€&nbsp;</span>
                    <input matInput type="number" step="0.01" formControlName="totalAmount" class="total-amount" />
                    <mat-hint>{{ 'invoices.inclVat' | translate }}</mat-hint>
                  </mat-form-field>
                </div>
              </form>
              <div class="file-row">
                @if (fileName()) {
                  <span class="file-name"><mat-icon>attach_file</mat-icon> {{ fileName() }}</span>
                }
                @if (editable()) {
                  <input #fileInput type="file" accept="application/pdf,image/*" hidden (change)="fileChosen($event)" />
                  <button mat-stroked-button type="button" class="act-update file-btn" (click)="fileInput.click()">
                    <mat-icon>upload_file</mat-icon> {{ (fileName() ? 'invoices.replaceFile' : 'invoices.addFile') | translate }}
                  </button>
                }
              </div>
            </mat-card-content>
          </mat-card>

          <!-- Lopende telling -->
          <div class="tally" [class.tally-ok]="lines().length > 0 && isZero(rest())">
            <span>{{ 'invoices.tallyInvoice' | translate }} <strong>{{ total() | money }}</strong></span>
            <span>{{ 'invoices.tallyChecked' | translate }} <strong class="tally-checked">{{ linesTotal() | money }}</strong></span>
            <span>
              @if (lines().length > 0 && isZero(rest())) {
                <mat-icon class="ok-icon">check_circle</mat-icon> {{ 'invoices.tallyComplete' | translate }}
              } @else {
                {{ (rest() > 0 ? 'invoices.tallyRest' : 'invoices.tallyOver') | translate }}
                <strong class="tally-rest">{{ absRest() | money }}</strong>
              }
            </span>
          </div>

          <!-- Op deze factuur -->
          <mat-card class="section-card lines-card">
            <mat-card-header><mat-card-title>{{ 'invoices.linesTitle' | translate }}</mat-card-title></mat-card-header>
            <mat-card-content>
              @if (lines().length === 0) {
                <p class="muted">{{ 'invoices.noLines' | translate }}</p>
              } @else {
                <table class="simple-table lines-table">
                  <thead><tr>
                    <th>{{ 'invoices.booking' | translate }}</th>
                    <th>{{ 'common.description' | translate }}</th>
                    <th class="cell-num">{{ 'invoices.agreed' | translate }}</th>
                    <th class="cell-num">{{ 'invoices.invoiced' | translate }}</th>
                    <th>{{ 'invoices.partial' | translate }}</th>
                    <th></th>
                  </tr></thead>
                  <tbody>
                    @for (l of lines(); track l.key) {
                      <tr class="line-row">
                        <td class="cell-nowrap">
                          @if (l.bookingId) { <a [routerLink]="['/bookings', l.bookingId]" target="_blank">{{ l.bookingNumber }}</a> }
                        </td>
                        <td>
                          {{ l.label }}
                          @if (l.newCost) { <span class="badge badge-warning new-cost-badge">{{ 'invoices.newCost' | translate }}</span> }
                          @if (l.names) { <div class="muted small">{{ l.names }}</div> }
                        </td>
                        <td class="cell-num">{{ l.agreed | money }}</td>
                        <td class="cell-num">
                          @if (editable()) {
                            <input class="amount-input" type="number" step="0.01" [value]="l.amount"
                                   (change)="setAmount(l.key, $any($event.target).value)" />
                          } @else {
                            {{ l.amount | money }}
                          }
                        </td>
                        <td>
                          <mat-checkbox class="partial-check" [checked]="l.partial" [disabled]="!editable() || !!l.newCost"
                                        (change)="setPartial(l.key, $event.checked)"
                                        [attr.title]="'invoices.partialHint' | translate"></mat-checkbox>
                        </td>
                        <td class="actions-cell">
                          @if (editable()) {
                            <button mat-icon-button class="act-delete remove-line-btn" type="button" (click)="removeLine(l.key)"
                                    [attr.aria-label]="'common.delete' | translate"><mat-icon>close</mat-icon></button>
                          }
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              }

              @if (editable()) {
                @if (newLineOpen()) {
                  <form [formGroup]="newLineForm" class="new-line-form">
                    <h4>{{ 'invoices.newLineTitle' | translate }}</h4>
                    <p class="muted small">{{ 'invoices.newLineHint' | translate }}</p>
                    <div class="row">
                      <mat-form-field appearance="outline" class="flex-1">
                        <mat-label>{{ 'invoices.booking' | translate }}</mat-label>
                        <input matInput formControlName="bookingSearch" class="booking-search" [matAutocomplete]="bookingAuto" />
                        <mat-autocomplete #bookingAuto="matAutocomplete" (optionSelected)="bookingChosen($event.option.value)">
                          @for (b of bookingOptions(); track b.bookingId) {
                            <mat-option [value]="b">{{ b.bookingNumber }} ({{ b.fromDate | date:'dd-MM-yyyy' }})</mat-option>
                          }
                        </mat-autocomplete>
                      </mat-form-field>
                      <mat-form-field appearance="outline" class="flex-1">
                        <mat-label>{{ 'purchase.category' | translate }}</mat-label>
                        <mat-select formControlName="category" class="new-category">
                          @for (c of categories; track c) {
                            <mat-option [value]="c">{{ 'purchase.categories.' + c | translate }}</mat-option>
                          }
                        </mat-select>
                      </mat-form-field>
                    </div>
                    <div class="row">
                      <mat-form-field appearance="outline" class="flex-2">
                        <mat-label>{{ 'common.description' | translate }}</mat-label>
                        <input matInput formControlName="description" class="new-description" />
                      </mat-form-field>
                      <mat-form-field appearance="outline" class="flex-1">
                        <mat-label>{{ 'common.amount' | translate }}</mat-label>
                        <span matTextPrefix>€&nbsp;</span>
                        <input matInput type="number" step="0.01" formControlName="amount" class="new-amount" />
                      </mat-form-field>
                    </div>
                    <div class="actions">
                      <button mat-button type="button" (click)="newLineOpen.set(false)">{{ 'common.cancel' | translate }}</button>
                      <button mat-raised-button color="primary" type="button" class="add-new-line-btn"
                              [disabled]="newLineForm.invalid || !newBooking()" (click)="addNewLine()">
                        <mat-icon>add</mat-icon> {{ 'common.add' | translate }}
                      </button>
                    </div>
                  </form>
                } @else {
                  <button mat-stroked-button type="button" class="act-create new-line-btn" (click)="openNewLine()">
                    <mat-icon>add</mat-icon> {{ 'invoices.newLine' | translate }}
                  </button>
                }
              }
            </mat-card-content>
          </mat-card>

          <!-- Stap 2: aanvinken -->
          @if (editable() && form.controls.supplierId.value) {
            <mat-card class="section-card open-card">
              <mat-card-header><mat-card-title>{{ 'invoices.step2' | translate }}</mat-card-title></mat-card-header>
              <mat-card-content>
                <div class="row filter-row">
                  <mat-form-field appearance="outline" class="flex-2" subscriptSizing="dynamic">
                    <mat-label>{{ 'common.search' | translate }}</mat-label>
                    <mat-icon matPrefix>search</mat-icon>
                    <input matInput class="open-search" [value]="query()" (input)="setQuery($any($event.target).value)"
                           [placeholder]="'invoices.searchHint' | translate" />
                    <mat-hint>{{ 'invoices.searchExplain' | translate }}</mat-hint>
                  </mat-form-field>
                  <mat-form-field appearance="outline" class="flex-1" subscriptSizing="dynamic">
                    <mat-label>{{ 'common.from' | translate }}</mat-label>
                    <input matInput type="date" class="period-from" [value]="from()" (change)="setFrom($any($event.target).value)" />
                  </mat-form-field>
                  <mat-form-field appearance="outline" class="flex-1" subscriptSizing="dynamic">
                    <mat-label>{{ 'common.until' | translate }}</mat-label>
                    <input matInput type="date" class="period-until" [value]="until()" (change)="setUntil($any($event.target).value)" />
                  </mat-form-field>
                </div>
                <mat-checkbox class="other-suppliers" [checked]="otherSuppliers()" (change)="setOtherSuppliers($event.checked)">
                  {{ 'invoices.otherSuppliers' | translate }}
                </mat-checkbox>

                @if (loadingOpen()) {
                  <div class="loading"><mat-spinner diameter="28"></mat-spinner></div>
                } @else if (openCosts().length === 0) {
                  <p class="muted">{{ (query() ? 'invoices.noMatches' : 'invoices.noOpenCosts') | translate }}</p>
                } @else {
                  <table class="simple-table open-table">
                    <thead><tr>
                      <th></th>
                      <th>{{ 'common.date' | translate }}</th>
                      <th>{{ 'invoices.booking' | translate }}</th>
                      <th>{{ 'invoices.travelers' | translate }}</th>
                      <th>{{ 'common.description' | translate }}</th>
                      <th>{{ 'purchase.reference' | translate }}</th>
                      <th class="cell-num">{{ 'invoices.agreed' | translate }}</th>
                      <th class="cell-num">{{ 'invoices.toInvoice' | translate }}</th>
                    </tr></thead>
                    <tbody>
                      @for (c of openCosts(); track c.bookingCostId) {
                        <tr class="open-row" [class.likely]="isLikely(c)" [class.selected]="isSelected(c)">
                          <td><mat-checkbox class="select-cost" [checked]="isSelected(c)" (change)="toggleCost(c, $event.checked)"></mat-checkbox></td>
                          <td class="cell-nowrap">{{ period(c) }}</td>
                          <td class="cell-nowrap">
                            @if (c.bookingId) { <a [routerLink]="['/bookings', c.bookingId]" target="_blank">{{ c.bookingNumber }}</a> }
                          </td>
                          <td>{{ namesOf(c) }}</td>
                          <td>
                            {{ c.description }}
                            @if (otherSuppliers() && c.supplierId !== form.controls.supplierId.value) {
                              <div class="muted small">{{ c.supplierName }}</div>
                            }
                            @if (!c.confirmed) { <span class="badge badge-neutral">{{ 'purchase.priceStatus.estimated' | translate }}</span> }
                            @if (isLikely(c)) { <span class="badge badge-success likely-badge">{{ 'invoices.likely' | translate }}</span> }
                          </td>
                          <td>{{ c.supplierReference }}</td>
                          <td class="cell-num">{{ c.agreedPrice | money }}</td>
                          <td class="cell-num">{{ c.toInvoice | money }}</td>
                        </tr>
                      }
                    </tbody>
                  </table>
                }
              </mat-card-content>
            </mat-card>
          }

          <!-- Stap 3: controle -->
          @if (invoice(); as inv) {
            @if (inv.checks.length > 0) {
              <mat-card class="section-card checks-card">
                <mat-card-header><mat-card-title>{{ 'invoices.step3' | translate }}</mat-card-title></mat-card-header>
                <mat-card-content>
                  @if (!isZero(inv.difference)) {
                    <p class="banner banner-warning difference-banner">
                      {{ 'invoices.differenceMessage' | translate: { amount: (inv.difference | money) } }}
                    </p>
                  }
                  <table class="simple-table checks-table">
                    <thead><tr>
                      <th>{{ 'invoices.booking' | translate }}</th>
                      <th>{{ 'common.description' | translate }}</th>
                      <th class="cell-num">{{ 'invoices.agreed' | translate }}</th>
                      <th class="cell-num">{{ 'invoices.invoicedBefore' | translate }}</th>
                      <th class="cell-num">{{ 'invoices.invoicedNow' | translate }}</th>
                      <th class="cell-num">{{ 'invoices.difference' | translate }}</th>
                      <th></th>
                    </tr></thead>
                    <tbody>
                      @for (c of inv.checks; track c.bookingCostId) {
                        <tr class="check-row" [class.above]="c.aboveTolerance">
                          <td class="cell-nowrap">{{ c.bookingNumber }}</td>
                          <td>{{ c.description }}</td>
                          <td class="cell-num">{{ c.agreedPrice | money }}</td>
                          <td class="cell-num">{{ c.invoicedBefore | money }}</td>
                          <td class="cell-num">{{ c.invoicedNow | money }}</td>
                          <td class="cell-num">{{ c.finalInvoice ? (c.difference | money) : '' }}</td>
                          <td>
                            @if (c.createdFromInvoice) {
                              <span class="badge badge-warning">{{ 'invoices.fromInvoice' | translate }}</span>
                            } @else if (!c.finalInvoice) {
                              <span class="badge badge-neutral">{{ 'invoices.partialShort' | translate }}</span>
                            } @else if (c.aboveTolerance) {
                              <span class="badge badge-danger above-badge"
                                    [title]="('invoices.toleranceLimit' | translate) + ' ' + (c.toleranceLimit | money)">
                                {{ 'invoices.aboveTolerance' | translate }}
                              </span>
                            } @else {
                              <span class="badge badge-success">{{ 'invoices.withinTolerance' | translate }}</span>
                            }
                          </td>
                        </tr>
                      }
                    </tbody>
                  </table>
                  @if (inv.secondPersonNeeded) {
                    <p class="muted small second-person-hint">{{ 'invoices.secondPersonHint' | translate }}</p>
                  }
                </mat-card-content>
              </mat-card>
            }
          }

          <!-- Afkeuren -->
          @if (rejecting()) {
            <mat-card class="section-card reject-card">
              <mat-card-content>
                <mat-form-field appearance="outline" class="full-width">
                  <mat-label>{{ 'invoices.rejectReason' | translate }}</mat-label>
                  <input matInput class="reject-reason" maxlength="255" [value]="rejectReason()"
                         (input)="rejectReason.set($any($event.target).value)" />
                </mat-form-field>
                <div class="actions">
                  <button mat-button type="button" (click)="rejecting.set(false)">{{ 'common.cancel' | translate }}</button>
                  <button mat-raised-button color="warn" type="button" class="confirm-reject-btn" (click)="reject()">
                    {{ 'invoices.reject' | translate }}
                  </button>
                </div>
              </mat-card-content>
            </mat-card>
          }

          <div class="actions bottom-actions">
            <span class="left">
              @if (canDelete()) {
                <button mat-stroked-button type="button" class="act-delete delete-btn" (click)="remove()">
                  <mat-icon>delete</mat-icon> {{ 'common.delete' | translate }}
                </button>
              }
            </span>
            <span class="right">
              @if (editable()) {
                <button mat-raised-button color="primary" type="button" class="save-btn" (click)="save()"
                        [disabled]="busy() || form.invalid || !dirty()">
                  <mat-icon>save</mat-icon> {{ 'common.save' | translate }}
                </button>
              }
              @if (canSubmit()) {
                <button mat-raised-button color="primary" type="button" class="submit-btn" (click)="submit()" [disabled]="busy()">
                  <mat-icon>send</mat-icon> {{ 'invoices.submit' | translate }}
                </button>
              }
              @if (canReject()) {
                <button mat-stroked-button type="button" class="act-delete reject-btn" (click)="rejecting.set(true)" [disabled]="busy()">
                  <mat-icon>block</mat-icon> {{ 'invoices.reject' | translate }}
                </button>
              }
              @if (canApprove()) {
                <button mat-raised-button color="primary" type="button" class="approve-btn" (click)="approve()" [disabled]="busy()">
                  <mat-icon>check</mat-icon> {{ 'invoices.approve' | translate }}
                </button>
              }
            </span>
          </div>
          @if (invoice()?.status === 'approved') {
            <p class="muted small approved-note">
              {{ 'invoices.approvedOn' | translate }} {{ invoice()!.approvedAt | date:'dd-MM-yyyy HH:mm' }}
            </p>
          }
        </div>

        @if (fileUrl()) {
          <aside class="file-pane">
            @if (fileIsPdf()) {
              <iframe class="file-frame" [src]="fileUrl()" title="pdf"></iframe>
            } @else {
              <img class="file-image" [src]="fileUrl()" alt="" />
            }
          </aside>
        }
      </div>
    }
  `,
  styles: [`
    .status-badge { margin-left: 8px; vertical-align: middle; font-size: 13px; }
    .editor { display: grid; grid-template-columns: minmax(0, 1fr); gap: 16px; }
    .editor.with-file { grid-template-columns: minmax(0, 3fr) minmax(320px, 2fr); }
    .file-pane { position: sticky; top: 0; height: calc(100vh - 120px); }
    .file-frame, .file-image { width: 100%; height: 100%; border: 1px solid #e0e0e0; border-radius: 8px; background: #fff; }
    .file-image { object-fit: contain; }
    .section-card:first-child { margin-top: 0; }
    .flex-2 { flex: 2; min-width: 0; }
    .file-row { display: flex; align-items: center; gap: 12px; margin-top: 8px; }
    .file-name { display: inline-flex; align-items: center; gap: 4px; color: var(--ui-text-muted); }
    .tally { display: flex; flex-wrap: wrap; gap: 24px; margin-top: 12px; padding: 10px 16px; border-radius: 8px;
             background: color-mix(in srgb, var(--act-send) 12%, #fff); }
    .tally-ok { background: color-mix(in srgb, var(--act-create) 12%, #fff); }
    .ok-icon { vertical-align: middle; color: var(--act-create); font-size: 18px; width: 18px; height: 18px; }
    .simple-table { width: 100%; border-collapse: collapse; font-size: 13px; }
    .simple-table th { text-align: left; font-weight: 500; color: var(--ui-text-muted); padding: 6px 8px; border-bottom: 1px solid #e0e0e0; }
    .simple-table td { padding: 6px 8px; border-bottom: 1px solid #f0f0f0; vertical-align: middle; }
    .simple-table tbody tr:nth-child(even) { background: #fafafa; }
    .open-row.selected { background: color-mix(in srgb, var(--theme-primary) 8%, #fff) !important; }
    .open-row.likely td { font-weight: 500; }
    .check-row.above td { color: var(--act-delete); }
    .amount-input { width: 100px; text-align: right; padding: 4px 6px; border: 1px solid #ccc; border-radius: 4px; font: inherit; }
    .muted { color: var(--ui-text-muted); }
    .small { font-size: 12px; }
    .badge { margin-left: 4px; }
    .filter-row { align-items: center; margin-bottom: 4px; }
    .other-suppliers { display: block; margin: 4px 0 8px; }
    .new-line-form { margin-top: 12px; padding: 12px; border: 1px dashed #ccc; border-radius: 8px; }
    .new-line-form h4 { margin: 0 0 4px; }
    .new-line-btn { margin-top: 12px; }
    .banner { padding: 8px 12px; border-radius: 6px; margin: 0 0 12px; }
    .banner-warning { background: color-mix(in srgb, var(--act-send) 15%, #fff); }
    .banner-danger { background: color-mix(in srgb, var(--act-delete) 12%, #fff); }
    .bottom-actions { display: flex; justify-content: space-between; margin-top: 16px; }
    .bottom-actions .right { display: flex; gap: 8px; flex-wrap: wrap; }
    .full-width { width: 100%; }
  `],
})
export class PurchaseInvoiceEditorComponent implements OnInit, OnDestroy {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private fb = inject(FormBuilder);
  private service = inject(PurchaseInvoiceService);
  private supplierService = inject(SupplierService);
  private bookingService = inject(BookingService);
  private auth = inject(AuthService);
  private confirmService = inject(ConfirmService);
  private sanitizer = inject(DomSanitizer);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private destroyRef = inject(DestroyRef);

  readonly categories = COST_CATEGORIES;

  loading = signal(true);
  busy = signal(false);
  invoice = signal<PurchaseInvoice | null>(null);
  suppliers = signal<Supplier[]>([]);
  lines = signal<LineDraft[]>([]);
  linesDirty = signal(false);
  total = signal(0);

  openCosts = signal<OpenCost[]>([]);
  loadingOpen = signal(false);
  query = signal('');
  from = signal<string | null>(null);
  until = signal<string | null>(null);
  otherSuppliers = signal(false);

  pendingFile = signal<File | null>(null);
  fileUrl = signal<SafeResourceUrl | null>(null);
  fileIsPdf = signal(true);
  private objectUrl: string | null = null;

  newLineOpen = signal(false);
  bookings = signal<Booking[]>([]);
  newBooking = signal<Booking | null>(null);
  private bookingSearch = signal('');
  private newLineCounter = 0;

  rejecting = signal(false);
  rejectReason = signal('');

  form = this.fb.group({
    supplierId: this.fb.control<string | null>(null, Validators.required),
    invoiceNumber: this.fb.nonNullable.control('', [Validators.required, Validators.maxLength(50)]),
    invoiceDate: this.fb.nonNullable.control(isoDate(new Date()), Validators.required),
    dueDate: this.fb.control<string | null>(null),
    totalAmount: this.fb.control<number | null>(null, Validators.required),
  });

  newLineForm = this.fb.group({
    bookingSearch: this.fb.control<string | Booking>(''),
    category: this.fb.nonNullable.control<CostCategory>('algemeen'),
    description: this.fb.nonNullable.control('', [Validators.required, Validators.maxLength(255)]),
    amount: this.fb.control<number | null>(null, Validators.required),
  });

  private openQuery$ = new Subject<void>();

  linesTotal = computed(() => this.lines().reduce((sum, l) => sum + (Number(l.amount) || 0), 0));
  rest = computed(() => Math.round((this.total() - this.linesTotal()) * 100) / 100);
  absRest = computed(() => Math.abs(this.rest()));
  fileName = computed(() => this.pendingFile()?.name ?? this.invoice()?.fileName ?? null);
  badge = computed(() => (this.invoice() ? invoiceStatusBadge(this.invoice()!.status) : ''));

  /** Inzien vanuit de lijst (`?readonly=true`): geen enkele knop die iets wijzigt. */
  readOnly = signal(this.route.snapshot.queryParamMap.get('readonly') === 'true');
  /** Nieuw met CREATE; bestaand met UPDATE, en niet meer na goedkeuren. */
  editable = computed(() => {
    const inv = this.invoice();
    if (!inv) return this.auth.hasAuthority('PURCHASE_INVOICE_CREATE');
    return !this.readOnly() && inv.status !== 'approved' && this.auth.hasAuthority('PURCHASE_INVOICE_UPDATE');
  });
  private formDirty = signal(false);
  dirty = computed(() => this.formDirty() || this.linesDirty() || !!this.pendingFile());
  canSubmit = computed(() => !this.readOnly() && !!this.invoice()?.canSubmit && !this.dirty() && this.auth.hasAuthority('PURCHASE_INVOICE_UPDATE'));
  canApprove = computed(() => !this.readOnly() && this.invoice()?.status === 'ready' && !this.dirty() && this.auth.hasAuthority('PURCHASE_INVOICE_APPROVE'));
  canReject = computed(() => {
    const s = this.invoice()?.status;
    return !this.readOnly() && (s === 'ready' || s === 'received') && !this.rejecting() && this.auth.hasAuthority('PURCHASE_INVOICE_APPROVE');
  });
  canDelete = computed(() => !this.readOnly() && !!this.invoice() && this.invoice()!.status !== 'approved' && this.auth.hasAuthority('PURCHASE_INVOICE_UPDATE'));

  bookingOptions = computed(() => {
    const q = this.bookingSearch().trim().toLowerCase();
    const all = this.bookings();
    return (q ? all.filter((b) => b.bookingNumber.toLowerCase().includes(q)) : all).slice(0, 20);
  });

  ngOnInit() {
    this.form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((v) => {
      this.total.set(Number(v.totalAmount) || 0);
      this.formDirty.set(this.form.dirty);
    });
    this.newLineForm.controls.bookingSearch.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((v) => {
      if (typeof v === 'string') {
        this.bookingSearch.set(v);
        this.newBooking.set(null);
      }
    });
    this.openQuery$.pipe(
      debounceTime(250),
      switchMap(() => this.fetchOpenCosts()),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((costs) => {
      this.openCosts.set(costs);
      this.loadingOpen.set(false);
    });

    this.supplierService.getAll().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (s) => this.suppliers.set([...s].sort((a, b) => a.name.localeCompare(b.name))),
    });

    const id = this.route.snapshot.paramMap.get('id');
    if (id && id !== 'new') {
      this.service.getById(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (inv) => {
          this.setInvoice(inv);
          this.loading.set(false);
          if (inv.fileName) this.loadFile(inv.purchaseInvoiceId);
          this.refreshOpen();
        },
        error: () => {
          this.notify('invoices.notFound');
          this.router.navigate(['/purchase-invoices']);
        },
      });
    } else {
      this.setDefaultPeriod();
      this.loading.set(false);
    }
  }

  ngOnDestroy() {
    if (this.objectUrl) URL.revokeObjectURL(this.objectUrl);
  }

  isZero(n: number | null | undefined): boolean {
    return Math.abs(n ?? 0) < CENT;
  }

  // ----- kop -----

  supplierChanged() {
    this.refreshOpen();
  }

  invoiceDateChanged() {
    this.setDefaultPeriod();
    this.refreshOpen();
  }

  fileChosen(event: Event) {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) return;
    this.pendingFile.set(file);
    this.showFile(file);
  }

  // ----- aanvinken -----

  setQuery(q: string) {
    this.query.set(q);
    this.refreshOpen();
  }

  setFrom(v: string) {
    this.from.set(v || null);
    this.refreshOpen();
  }

  setUntil(v: string) {
    this.until.set(v || null);
    this.refreshOpen();
  }

  setOtherSuppliers(v: boolean) {
    this.otherSuppliers.set(v);
    this.refreshOpen();
  }

  isSelected(c: OpenCost): boolean {
    return this.lines().some((l) => l.bookingCostId === c.bookingCostId);
  }

  /** Een open post van precies het restbedrag: waarschijnlijk de ontbrekende regel. */
  isLikely(c: OpenCost): boolean {
    const rest = this.rest();
    return rest > CENT && !this.isSelected(c) && Math.abs(c.toInvoice - rest) < CENT;
  }

  toggleCost(c: OpenCost, checked: boolean) {
    if (checked) {
      if (this.isSelected(c)) return;
      this.lines.update((ls) => [...ls, {
        key: c.bookingCostId,
        bookingCostId: c.bookingCostId,
        newCost: null,
        bookingId: c.bookingId,
        bookingNumber: c.bookingNumber,
        label: c.description,
        names: this.namesOf(c),
        date: c.fromDate,
        agreed: c.agreedPrice,
        amount: c.toInvoice,
        partial: false,
      }]);
    } else {
      this.lines.update((ls) => ls.filter((l) => l.bookingCostId !== c.bookingCostId));
    }
    this.linesDirty.set(true);
  }

  namesOf(c: OpenCost): string {
    const first = c.names.slice(0, 2).join(', ');
    const more = c.names.length > 2 ? ' …' : '';
    return c.travelerCount > 0 ? `${first}${more} (${c.travelerCount})` : first;
  }

  period(c: OpenCost): string {
    const fmt = (d: string | null) => (d ? d.split('-').reverse().slice(0, 2).join('-') : '');
    if (!c.fromDate) return '';
    return c.untilDate && c.untilDate !== c.fromDate ? `${fmt(c.fromDate)} – ${fmt(c.untilDate)}` : fmt(c.fromDate);
  }

  // ----- regels -----

  setAmount(key: string, value: string) {
    const amount = Number(value);
    this.lines.update((ls) => ls.map((l) => (l.key === key ? { ...l, amount: Number.isFinite(amount) ? amount : 0 } : l)));
    this.linesDirty.set(true);
  }

  setPartial(key: string, partial: boolean) {
    this.lines.update((ls) => ls.map((l) => (l.key === key ? { ...l, partial } : l)));
    this.linesDirty.set(true);
  }

  removeLine(key: string) {
    this.lines.update((ls) => ls.filter((l) => l.key !== key));
    this.linesDirty.set(true);
  }

  openNewLine() {
    this.newLineForm.reset({ bookingSearch: '', category: 'algemeen', description: '', amount: this.rest() > 0 ? this.rest() : null });
    this.newBooking.set(null);
    this.newLineOpen.set(true);
    if (this.bookings().length === 0) {
      this.bookingService.getAll().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (b) => this.bookings.set([...b].sort((x, y) => y.bookingNumber.localeCompare(x.bookingNumber))),
      });
    }
  }

  bookingChosen(booking: Booking) {
    this.newBooking.set(booking);
    this.newLineForm.controls.bookingSearch.setValue(booking.bookingNumber, { emitEvent: false });
  }

  addNewLine() {
    const booking = this.newBooking();
    const v = this.newLineForm.getRawValue();
    if (!booking || this.newLineForm.invalid) return;
    const description = v.description.trim();
    this.lines.update((ls) => [...ls, {
      key: `new-${++this.newLineCounter}`,
      bookingCostId: null,
      newCost: { bookingId: booking.bookingId, category: v.category, description },
      bookingId: booking.bookingId,
      bookingNumber: booking.bookingNumber,
      label: description,
      names: null,
      date: null,
      agreed: null,
      amount: Number(v.amount),
      partial: false,
    }]);
    this.linesDirty.set(true);
    this.newLineOpen.set(false);
  }

  // ----- opslaan en de stappen -----

  save() {
    if (this.form.invalid || !this.editable()) return;
    const v = this.form.getRawValue();
    const payload: PurchaseInvoiceSave = {
      supplierId: v.supplierId!,
      invoiceNumber: v.invoiceNumber.trim(),
      invoiceDate: v.invoiceDate,
      dueDate: v.dueDate || null,
      totalAmount: Number(v.totalAmount),
      lines: this.lines().map((l) => ({
        bookingCostId: l.bookingCostId,
        newCost: l.newCost,
        description: l.newCost ? l.label : null,
        amount: Number(l.amount),
        partial: l.partial,
      })),
    };
    const current = this.invoice();
    const request = current ? this.service.update(current.purchaseInvoiceId, payload) : this.service.create(payload);
    this.busy.set(true);
    request.pipe(
      switchMap((saved) => {
        const file = this.pendingFile();
        return file ? this.service.attachFile(saved.purchaseInvoiceId, file) : of(saved);
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: (saved) => {
        this.busy.set(false);
        this.pendingFile.set(null);
        this.setInvoice(saved);
        this.notify('invoices.saved');
        if (!current) {
          this.router.navigate(['/purchase-invoices', saved.purchaseInvoiceId], { replaceUrl: true });
        }
        this.refreshOpen();
      },
      error: (err) => this.fail(err),
    });
  }

  submit() {
    this.run(this.service.submit(this.invoice()!.purchaseInvoiceId), 'invoices.submitted');
  }

  approve() {
    this.run(this.service.approve(this.invoice()!.purchaseInvoiceId), 'invoices.approved');
  }

  reject() {
    const reason = this.rejectReason().trim() || null;
    this.run(this.service.reject(this.invoice()!.purchaseInvoiceId, reason), 'invoices.rejected', () => this.rejecting.set(false));
  }

  async remove() {
    const inv = this.invoice();
    if (!inv) return;
    const ok = await this.confirmService.confirmDelete(
      this.translate.instant('invoices.deleteConfirm', { number: inv.invoiceNumber }));
    if (!ok) return;
    this.service.delete(inv.purchaseInvoiceId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.notify('common.deleted');
        this.router.navigate(['/purchase-invoices']);
      },
      error: (err) => this.fail(err),
    });
  }

  private run(request: Observable<PurchaseInvoice>, messageKey: string, after?: () => void) {
    this.busy.set(true);
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (inv) => {
        this.busy.set(false);
        this.setInvoice(inv);
        after?.();
        this.notify(messageKey);
      },
      error: (err) => this.fail(err),
    });
  }

  private setInvoice(inv: PurchaseInvoice) {
    this.invoice.set(inv);
    this.form.reset({
      supplierId: inv.supplierId,
      invoiceNumber: inv.invoiceNumber,
      invoiceDate: inv.invoiceDate,
      dueDate: inv.dueDate,
      totalAmount: inv.totalAmount,
    });
    this.total.set(inv.totalAmount);
    if (this.editable()) this.form.enable(); else this.form.disable();
    this.formDirty.set(false);
    this.lines.set(inv.lines.map((l) => ({
      key: l.bookingCostId ?? l.purchaseInvoiceLineId,
      bookingCostId: l.bookingCostId,
      newCost: null,
      bookingId: l.bookingId,
      bookingNumber: l.bookingNumber,
      label: l.costDescription ?? l.description ?? '',
      names: null,
      date: null,
      agreed: inv.checks.find((c) => c.bookingCostId === l.bookingCostId)?.agreedPrice ?? null,
      amount: l.amount,
      partial: l.partial,
    })));
    this.linesDirty.set(false);
    if (!this.from() && !this.until()) this.setDefaultPeriod();
  }

  /** Standaard: de twee maanden vóór de factuurmaand tot en met de maand erna (§6.2: "de periode vóór de factuurdatum"). */
  private setDefaultPeriod() {
    const date = this.form.controls.invoiceDate.value;
    if (!date) return;
    this.from.set(shiftMonths(date, -2, false));
    this.until.set(shiftMonths(date, 1, true));
  }

  private refreshOpen() {
    if (!this.form.controls.supplierId.value || !this.editable()) {
      this.openCosts.set([]);
      return;
    }
    this.loadingOpen.set(true);
    this.openQuery$.next();
  }

  private fetchOpenCosts(): Observable<OpenCost[]> {
    const supplierId = this.form.controls.supplierId.value;
    if (!supplierId) return of([]);
    return this.service.openCosts({
      supplierId,
      from: this.from(),
      until: this.until(),
      q: this.query(),
      otherSuppliers: this.otherSuppliers(),
      invoiceId: this.invoice()?.purchaseInvoiceId ?? null,
    }).pipe(catchError(() => of([] as OpenCost[])));
  }

  private loadFile(id: string) {
    this.service.file(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (blob) => this.showFile(blob),
      error: () => this.fileUrl.set(null),
    });
  }

  private showFile(blob: Blob) {
    if (this.objectUrl) URL.revokeObjectURL(this.objectUrl);
    this.objectUrl = URL.createObjectURL(blob);
    this.fileIsPdf.set(blob.type === 'application/pdf' || blob.type === '');
    this.fileUrl.set(this.sanitizer.bypassSecurityTrustResourceUrl(this.objectUrl));
  }

  private fail(err: { status?: number; error?: { message?: string } } | null) {
    this.busy.set(false);
    const fallback = err?.status === 409 ? 'invoices.conflict' : 'common.saveError';
    this.snackBar.open(err?.error?.message ?? this.translate.instant(fallback), this.translate.instant('common.close'), { duration: 7000 });
  }

  private notify(key: string) {
    this.snackBar.open(this.translate.instant(key), this.translate.instant('common.close'), { duration: 3000 });
  }
}
