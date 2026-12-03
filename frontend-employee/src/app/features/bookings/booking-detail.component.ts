import { Component, computed, DestroyRef, inject, OnInit, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { RowActionsComponent } from '../../shared/components/row-actions.component';
import { PaymentStatusBadgeComponent } from '../../shared/components/payment-status-badge.component';
import { BookingStatusBadgeComponent } from '../../shared/components/booking-status-badge.component';
import { MolliePaymentViewDialogComponent } from '../mollie/mollie-payment-view-dialog.component';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { MatDividerModule } from '@angular/material/divider';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ConfirmService } from '../../shared/services/confirm.service';
import { Booking, BookingService } from './booking.service';
import { BookingLineService } from './booking-line.service';
import { BookingActivityService } from './booking-activity.service';
import { BookingLineDialogComponent, BookingLineDialogData } from './booking-line-dialog.component';
import { BookingActivityDialogComponent, BookingActivityDialogData } from './booking-activity-dialog.component';
import { BookingEditDialogComponent, BookingEditDialogData } from './booking-edit-dialog.component';
import { BookingStatusRevertDialogComponent, BookingStatusRevertDialogData } from './booking-status-revert-dialog.component';
import { BookingStatusHistoryDialogComponent, BookingStatusHistoryDialogData } from './booking-status-history-dialog.component';
import { BookingPurchaseCardComponent } from '../purchases/booking-purchase-card.component';
import { NotificationsCardComponent } from '../notifications/notifications-card.component';
import { BookerDialogComponent, BookerDialogData } from '../bookers/booker-dialog.component';
import { BookerSelectDialogComponent } from '../bookers/booker-select-dialog.component';
import { BookerService } from '../bookers/booker.service';
import { TravelerService } from '../travelers/traveler.service';
import { TravelerDialogComponent, TravelerDialogData } from '../travelers/traveler-dialog.component';
import { DietaryBadgesComponent } from '../../shared/components/dietary-badges.component';
import { MolliePaymentService } from '../mollie/mollie-payment.service';
import { DocumentService } from '../documents/document.service';
import { BookingMessagesCardComponent } from './booking-messages-card.component';
import { TimelineItem } from './booking-timeline';
import { DocumentPortalDialogComponent } from '../documents/document-portal-dialog.component';
import { SentEmailService } from './sent-email.service';
import { SentEmailViewDialogComponent } from './sent-email-view-dialog.component';
import { DocumentUploadDialogComponent, DocumentUploadDialogData } from '../documents/document-upload-dialog.component';
import {
  EmailTemplatePreviewDialogComponent,
  EmailTemplatePreviewDialogData,
} from '../email-templates/email-template-preview-dialog.component';
import { AuthService } from '../../core/auth/auth.service';
import { Booker, Traveler, BookingLine, BookingActivity, MolliePayment, Document, SentEmail } from '../../shared/models';
import { DatePipe, Location } from '@angular/common';
import { forkJoin } from 'rxjs';
import { MoneyPipe } from '../../shared/pipes/money.pipe';

@Component({
  selector: 'app-booking-detail',
  standalone: true,
  imports: [
    DietaryBadgesComponent,
    MoneyPipe,
    ReactiveFormsModule,
    RouterLink,
    BookingMessagesCardComponent,
    NotificationsCardComponent,
    BookingPurchaseCardComponent,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    RowActionsComponent,
    PaymentStatusBadgeComponent,
    BookingStatusBadgeComponent,
    MatIconModule,
    MatProgressSpinnerModule,
    MatSnackBarModule,
    MatTableModule,
    MatDividerModule,
    MatDialogModule,
    DatePipe,
    TranslatePipe,
  ],
  template: `
    <a routerLink="/bookings" class="back-link">
      <mat-icon>arrow_back</mat-icon> {{ 'bookings.backToBookings' | translate }}
    </a>

    <h1 class="page-title">
      {{ isNew() ? ('bookings.newBookingTitle' | translate) : ((readOnly() ? 'bookings.viewBookingTitle' : 'bookings.editBookingTitle') | translate) + ' — ' + currentBookingNumber() }}
    </h1>

    @if (loading()) {
      <div class="loading">
        <mat-spinner diameter="40"></mat-spinner>
      </div>
    } @else {
      <div class="detail-columns">
        <div class="column">
        <!-- LEFT TOP: Booking details -->
        <mat-card class="detail-card">
          <mat-card-header>
            <mat-card-title>{{ 'bookings.bookingDetails' | translate }}</mat-card-title>
            @if (!isNew() && can('BOOKING_UPDATE')) {
              <button mat-stroked-button class="act-update card-header-btn"
                      (click)="openBookingEditDialog()">
                <mat-icon>edit</mat-icon> {{ 'common.edit' | translate }}
              </button>
            }
          </mat-card-header>
          <mat-card-content>
            @if (!isNew()) {
              <dl class="kv-list">
                <dt>{{ 'bookings.bookingNumber' | translate }}</dt>
                <dd>{{ currentBookingNumber() }}</dd>
                <dt>{{ 'common.status' | translate }}</dt>
                <dd><app-booking-status-badge [status]="currentBookingStatus()" /></dd>
                <dt>{{ 'bookings.fromDateComputed' | translate }}</dt>
                <dd>{{ currentFromDate() | date:'dd-MM-yyyy' }}</dd>
                <dt>{{ 'bookings.untilDateComputed' | translate }}</dt>
                <dd>{{ currentUntilDate() | date:'dd-MM-yyyy' }}</dd>
                <dt>{{ 'bookings.totalComputed' | translate }}</dt>
                <dd class="total">{{ currentTotalSum() | money }}</dd>
                @if (currentBooking()?.quoteConfirmed) {
                  <dt>{{ 'bookings.quoteConfirmedOn' | translate }}</dt>
                  <dd class="quote-confirmed">{{ currentBooking()!.quoteConfirmedAt | date:'dd-MM-yyyy HH:mm' }}</dd>
                }
              </dl>
              @if (canRevert() || canComplete() || authService.hasAuthority('BOOKING_READ')) {
                <div class="status-actions">
                  @if (canRevert()) {
                    <button mat-stroked-button class="act-update revert-status-btn" [disabled]="revertBlocked()"
                            (click)="openRevertDialog()">
                      <mat-icon>undo</mat-icon> {{ 'bookingStatus.revert' | translate }}
                    </button>
                  }
                  @if (canComplete()) {
                    <button mat-stroked-button class="act-update complete-btn" (click)="completeBooking()">
                      <mat-icon>done_all</mat-icon> {{ 'bookingStatus.complete' | translate }}
                    </button>
                  }
                  <button mat-button class="history-btn" (click)="openStatusHistory()">
                    <mat-icon>history</mat-icon> {{ 'bookingStatus.history' | translate }}
                  </button>
                  @if (canRevert() && revertBlocked()) {
                    <span class="quote-hint revert-hint">{{ 'bookingStatus.revertPaidHint' | translate }}</span>
                  }
                </div>
              }
              @if (canSendQuote()) {
                <div class="quote-actions">
                  <button mat-stroked-button class="act-send send-quote-btn"
                          [disabled]="sendingQuote() || !booker()?.emailaddress"
                          (click)="sendQuote()">
                    <mat-icon>send</mat-icon> {{ 'bookings.sendQuote' | translate }}
                  </button>
                  @if (!booker()?.emailaddress) {
                    <span class="quote-hint">{{ 'bookings.sendQuoteNeedsBooker' | translate }}</span>
                  }
                </div>
              }
            } @else {
              <dl class="kv-list">
                <dt>{{ 'common.status' | translate }}</dt>
                <dd><app-booking-status-badge [status]="currentBookingStatus()" /></dd>
              </dl>
              <p class="concept-note">{{ 'bookings.conceptNotice' | translate }}</p>
            }
          </mat-card-content>
        </mat-card>

        <!-- LEFT BOTTOM: Booking Lines (Accommodations) -->
        <mat-card class="detail-card">
          <mat-card-header>
            <mat-card-title>{{ 'bookings.accommodations' | translate }}</mat-card-title>
            @if (can('BOOKING_CREATE')) {
              <button mat-stroked-button class="act-create card-header-btn"
                      (click)="openBookingLineDialog()">
                <mat-icon>add</mat-icon> {{ 'common.add' | translate }}
              </button>
            }
          </mat-card-header>
          <mat-card-content>
            @if (bookingLines().length > 0) {
              <table mat-table [dataSource]="bookingLines()" class="full-width">
                <ng-container matColumnDef="accommodation">
                  <th mat-header-cell *matHeaderCellDef>{{ 'bookingLine.accommodation' | translate }}</th>
                  <td mat-cell *matCellDef="let line">
                    <div class="accommodation-cell">
                      <mat-icon class="accommodation-icon">hotel</mat-icon>
                      <div>
                        <div class="accommodation-name">
                          {{ line.accommodationName }}
                          @if (line.accommodationListed === false) {
                            <span class="badge badge-neutral unlisted-badge" [title]="'bookingLine.unlistedBadge' | translate">{{ 'bookings.unlisted' | translate }}</span>
                          }
                        </div>
                        <div class="accommodation-supplier">{{ line.supplierName }}</div>
                      </div>
                    </div>
                  </td>
                </ng-container>
                <ng-container matColumnDef="period">
                  <th mat-header-cell *matHeaderCellDef>{{ 'bookingLine.period' | translate }}</th>
                  <td mat-cell *matCellDef="let line" class="cell-nowrap">{{ line.fromDate | date:'dd-MM-yyyy' }} – {{ line.untilDate | date:'dd-MM-yyyy' }}</td>
                </ng-container>
                <ng-container matColumnDef="price">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'common.price' | translate }}</th>
                  <td mat-cell *matCellDef="let line" class="cell-num">{{ line.price | money }}</td>
                </ng-container>
                <ng-container matColumnDef="actions">
                  <th mat-header-cell *matHeaderCellDef class="actions-header">{{ 'common.actions' | translate }}</th>
                  <td mat-cell *matCellDef="let line" class="actions-cell">
                    <app-row-actions [canEdit]="can('BOOKING_UPDATE')" [canDelete]="can('BOOKING_DELETE')"
                                     (edit)="openBookingLineDialog(line)" (remove)="deleteBookingLine(line)" />
                  </td>
                </ng-container>
                <tr mat-header-row *matHeaderRowDef="bookingLineColumns"></tr>
                <tr mat-row *matRowDef="let row; columns: bookingLineColumns;"></tr>
              </table>
            } @else {
              <p class="empty-text">{{ 'bookings.noAccommodationsYet' | translate }}</p>
            }
          </mat-card-content>
        </mat-card>

      @if (!isNew()) {
        <mat-card class="detail-card">
          <mat-card-header>
            <mat-card-title>{{ 'bookingActivity.title' | translate }}</mat-card-title>
            @if (can('BOOKING_CREATE')) {
              <button mat-stroked-button class="act-create card-header-btn"
                      (click)="openBookingActivityDialog()">
                <mat-icon>add</mat-icon> {{ 'common.add' | translate }}
              </button>
            }
          </mat-card-header>
          <mat-card-content>
            @if (bookingActivities().length > 0) {
              <table mat-table [dataSource]="bookingActivities()" class="full-width">
                <ng-container matColumnDef="activity">
                  <th mat-header-cell *matHeaderCellDef>{{ 'bookingActivity.activity' | translate }}</th>
                  <td mat-cell *matCellDef="let ba">
                    <div class="activity-cell">
                      <mat-icon class="activity-icon">local_activity</mat-icon>
                      <div>
                        <div class="activity-name">
                          {{ ba.activityName }}
                          @if (ba.activityListed === false) {
                            <span class="badge badge-neutral unlisted-badge" [title]="'bookingActivity.unlistedBadge' | translate">{{ 'bookings.unlisted' | translate }}</span>
                          }
                        </div>
                        <div class="activity-type">{{ 'activity.' + ba.activityType?.toLowerCase() | translate }}</div>
                      </div>
                    </div>
                  </td>
                </ng-container>
                <ng-container matColumnDef="period">
                  <th mat-header-cell *matHeaderCellDef>{{ 'bookingActivity.dateAndTimes' | translate }}</th>
                  <td mat-cell *matCellDef="let ba" class="cell-nowrap">
                    <div>{{ ba.activityDate | date:'dd-MM-yyyy' }}</div>
                    @if (hasTimes(ba)) {
                      <div class="activity-type">
                        {{ ba.fromTime?.substring(0, 5) }} – {{ ba.untilTime?.substring(0, 5) }}
                        @if (ba.untilTime < ba.fromTime) {
                          {{ 'bookingActivity.nextDay' | translate }}
                        }
                      </div>
                    }
                  </td>
                </ng-container>
                <ng-container matColumnDef="totalPrice">
                  <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'bookingActivity.totalPrice' | translate }}</th>
                  <td mat-cell *matCellDef="let ba" class="cell-num">{{ ba.totalPrice | money }}</td>
                </ng-container>
                <ng-container matColumnDef="activityActions">
                  <th mat-header-cell *matHeaderCellDef class="actions-header">{{ 'common.actions' | translate }}</th>
                  <td mat-cell *matCellDef="let ba" class="actions-cell">
                    <app-row-actions [canEdit]="can('BOOKING_UPDATE')" [canDelete]="can('BOOKING_DELETE')"
                                     (edit)="openBookingActivityDialog(ba)" (remove)="deleteBookingActivity(ba)" />
                  </td>
                </ng-container>
                <tr mat-header-row *matHeaderRowDef="bookingActivityColumns"></tr>
                <tr mat-row *matRowDef="let row; columns: bookingActivityColumns;"></tr>
              </table>
            } @else {
              <p class="empty-text">{{ 'bookingActivity.noActivitiesYet' | translate }}</p>
            }
          </mat-card-content>
        </mat-card>

          @if (authService.hasAuthority('PAYMENT_READ')) {
            <mat-card class="detail-card">
              <mat-card-header>
                <mat-card-title>{{ 'bookings.payments' | translate }}</mat-card-title>
                @if (can('PAYMENT_CREATE')) {
                  <button mat-stroked-button class="act-create card-header-btn"
                          (click)="showNewPaymentForm.set(!showNewPaymentForm())">
                    <mat-icon>add</mat-icon> {{ 'common.add' | translate }}
                  </button>
                }
              </mat-card-header>
              <mat-card-content>
                <!-- New payment form -->
                @if (showNewPaymentForm()) {
                  <div class="new-payment-form">
                    <form [formGroup]="newPaymentForm" (ngSubmit)="onCreatePayment()">
                      <div class="row">
                        <mat-form-field appearance="outline">
                          <mat-label>{{ 'common.description' | translate }}</mat-label>
                          <input matInput formControlName="description" />
                        </mat-form-field>
                        <mat-form-field appearance="outline">
                          <mat-label>{{ 'common.amount' | translate }}</mat-label>
                          <span matTextPrefix>&euro;&nbsp;</span>
                          <input matInput type="number" formControlName="amount" />
                        </mat-form-field>
                      </div>
                      <div class="actions">
                        <button mat-button type="button" (click)="showNewPaymentForm.set(false)">{{ 'common.cancel' | translate }}</button>
                        <button mat-raised-button color="primary" type="submit"
                                [disabled]="creatingPayment() || newPaymentForm.invalid">
                          @if (creatingPayment()) {
                            <mat-spinner diameter="20"></mat-spinner>
                          } @else {
                            <ng-container><mat-icon>add</mat-icon> {{ 'common.add' | translate }}</ng-container>
                          }
                        </button>
                      </div>
                    </form>
                  </div>
                  <mat-divider class="form-divider"></mat-divider>
                }

                <!-- Payments table -->
                @if (paymentsLoading()) {
                  <div class="loading-inline">
                    <mat-spinner diameter="30"></mat-spinner>
                  </div>
                } @else if (payments().length > 0) {
                  <table mat-table [dataSource]="payments()" class="full-width">
                    <ng-container matColumnDef="description">
                      <th mat-header-cell *matHeaderCellDef>{{ 'common.description' | translate }}</th>
                      <td mat-cell *matCellDef="let p">
                        {{ p.description }}
                        @if (p.paymentType && p.paymentType !== 'overig') {
                          <div class="payment-type">{{ 'payments.types.' + p.paymentType | translate }}</div>
                        }
                      </td>
                    </ng-container>

                    <ng-container matColumnDef="amount">
                      <th mat-header-cell *matHeaderCellDef class="cell-num">{{ 'common.amount' | translate }}</th>
                      <td mat-cell *matCellDef="let p" class="cell-num">{{ p.amount | money }}</td>
                    </ng-container>

                    <ng-container matColumnDef="status">
                      <th mat-header-cell *matHeaderCellDef>{{ 'common.status' | translate }}</th>
                      <td mat-cell *matCellDef="let p">
                        <app-payment-status-badge [status]="currentPaymentStatus(p.molliePaymentId)" />
                      </td>
                    </ng-container>

                    <ng-container matColumnDef="dueDate">
                      <th mat-header-cell *matHeaderCellDef>{{ 'payments.dueDate' | translate }}</th>
                      <td mat-cell *matCellDef="let p" class="due-date cell-nowrap">{{ p.dueDate ? (p.dueDate | date:'dd-MM-yyyy') : '—' }}</td>
                    </ng-container>

                    <ng-container matColumnDef="actions">
                      <th mat-header-cell *matHeaderCellDef class="actions-header">{{ 'common.actions' | translate }}</th>
                      <td mat-cell *matCellDef="let p" class="actions-cell">
                        <app-row-actions [canView]="authService.hasAuthority('PAYMENT_READ')" (view)="viewPayment(p)" />
                      </td>
                    </ng-container>

                    <tr mat-header-row *matHeaderRowDef="paymentColumns"></tr>
                    <tr mat-row *matRowDef="let row; columns: paymentColumns;"></tr>
                  </table>
                } @else {
                  <p class="empty-text">{{ 'bookings.noPaymentsLinked' | translate }}</p>
                }
              </mat-card-content>
            </mat-card>
          }
      }
        @if (!isNew() && bookingId && authService.hasAuthority('PURCHASE_READ')) {
          <!-- Inkoop: wat de boeking kost, marge en wat nog aan leveranciers betaald moet worden (nooit in het portaal) -->
          <app-booking-purchase-card [bookingId]="bookingId" [lines]="bookingLines()" [activities]="bookingActivities()" />
        }
        </div>

        <div class="column">
        @if (!isNew() && authService.hasAuthority('NOTIFICATION_READ')) {
          <!-- afhandelen kan de boeking afronden (weer thuis en geen open meldingen meer): status opnieuw laden -->
          <app-notifications-card [bookingId]="bookingId" (handled)="reloadBookingData()" />
        }
        <!-- RIGHT TOP: Booker info -->
        <mat-card class="detail-card">
          <mat-card-header>
            <mat-card-title>{{ 'bookings.mainBooker' | translate }}</mat-card-title>
            <span class="card-header-actions">
              @if (booker() && !isNew() && can('BOOKING_UPDATE')) {
                <button mat-stroked-button class="act-update"
                        (click)="openBookerDialog()">
                  <mat-icon>edit</mat-icon> {{ 'common.edit' | translate }}
                </button>
              }
              @if (booker() && !isNew() && can('BOOKING_DELETE')) {
                <button mat-stroked-button class="act-delete"
                        (click)="removeBooker()">
                  <mat-icon>delete</mat-icon> {{ 'common.delete' | translate }}
                </button>
              }
              @if (!booker() && !isNew() && can('BOOKING_CREATE')) {
                <button mat-stroked-button class="act-create"
                        (click)="openBookerSelectDialog()">
                  <mat-icon>add</mat-icon> {{ 'common.add' | translate }}
                </button>
              }
            </span>
          </mat-card-header>
          <mat-card-content>
            @if (booker()) {
              <dl class="kv-list">
                <dt>{{ 'common.name' | translate }}</dt>
                <dd>{{ booker()!.firstname }} {{ booker()!.prefix }} {{ booker()!.lastname }}</dd>
                <dt>{{ 'bookings.callsign' | translate }}</dt>
                <dd>{{ booker()!.callsign }}</dd>
                <dt>{{ 'common.telephone' | translate }}</dt>
                <dd>{{ booker()!.telephone }}</dd>
                <dt>{{ 'common.email' | translate }}</dt>
                <dd class="email">{{ booker()!.emailaddress }}</dd>
                <dt>{{ 'common.birthdate' | translate }}</dt>
                <dd>{{ booker()!.birthdate | date:'dd-MM-yyyy' }}</dd>
              </dl>
            } @else {
              <p class="empty-text">{{ 'bookings.noBookerLinked' | translate }}</p>
            }
          </mat-card-content>
        </mat-card>

        <!-- RIGHT MIDDLE: Travelers -->
        <mat-card class="detail-card">
          <mat-card-header>
            <mat-card-title>{{ 'bookings.travelers' | translate }}</mat-card-title>
            @if (can('BOOKING_CREATE')) {
              <button mat-stroked-button class="act-create card-header-btn add-traveler-btn"
                      (click)="addTraveler()">
                <mat-icon>add</mat-icon> {{ 'common.add' | translate }}
              </button>
            }
          </mat-card-header>
          <mat-card-content>
            @if (travelers().length > 0) {
              <table mat-table [dataSource]="travelers()" class="full-width">
                <ng-container matColumnDef="name">
                  <th mat-header-cell *matHeaderCellDef>{{ 'common.name' | translate }}</th>
                  <td mat-cell *matCellDef="let t">
                    {{ t.firstname }} {{ t.prefix }} {{ t.lastname }}
                    <!-- Dieetwensen direct onder de naam: wie waar op moet letten, zonder de dialog te openen. -->
                    <app-dietary-badges class="traveler-dietary" [requirements]="t.dietaryRequirements" [notes]="t.dietaryNotes" />
                  </td>
                </ng-container>
                <ng-container matColumnDef="birthdate">
                  <th mat-header-cell *matHeaderCellDef>{{ 'common.birthdate' | translate }}</th>
                  <td mat-cell *matCellDef="let t" class="cell-nowrap">{{ t.birthdate | date:'dd-MM-yyyy' }}</td>
                </ng-container>
                <ng-container matColumnDef="actions">
                  <th mat-header-cell *matHeaderCellDef class="actions-header">{{ 'common.actions' | translate }}</th>
                  <td mat-cell *matCellDef="let t" class="actions-cell">
                    <app-row-actions [canEdit]="can('BOOKING_UPDATE')" [canDelete]="can('BOOKING_DELETE')"
                                     (edit)="openTravelerDialog(t)" (remove)="deleteTraveler(t)" />
                  </td>
                </ng-container>
                <tr mat-header-row *matHeaderRowDef="travelerColumns"></tr>
                <tr mat-row *matRowDef="let row; columns: travelerColumns;"></tr>
              </table>
            } @else {
              <p class="empty-text">{{ 'bookings.noTravelersRegistered' | translate }}</p>
            }
          </mat-card-content>
        </mat-card>

      @if (!isNew()) {
        <app-booking-messages-card
          [emails]="sentEmails()" [documents]="documents()" [payments]="payments()" [paymentStatus]="paymentStatusMap()"
          [canSendEmail]="!!booker() && can('EMAIL_SEND')" [canAddDocument]="can('DOCUMENT_CREATE')"
          [canReadEmail]="authService.hasAuthority('BOOKING_READ')" [canReadDocument]="authService.hasAuthority('DOCUMENT_READ')"
          [canReadPayment]="authService.hasAuthority('PAYMENT_READ')" [canEditDocument]="can('DOCUMENT_UPDATE')"
          (newEmail)="openEmailDialog()" (newDocument)="openDocumentUploadDialog()"
          (view)="viewTimelineItem($event)" (editDocument)="editDocumentPortal($event)" />
      }
        </div>
      </div>
    }
  `,
  styles: [`
    .unlisted-badge { margin-left: 4px; font-size: 10.5px; vertical-align: middle; }
    .traveler-dietary { display: block; margin-top: 3px; }
    .payment-type { font-size: 12px; color: var(--ui-text-muted); }
    .status-actions { display: flex; align-items: center; flex-wrap: wrap; gap: 8px 12px; margin-top: 16px; }
    .quote-actions { display: flex; align-items: center; flex-wrap: wrap; gap: 8px 12px; margin-top: 16px; }
    .quote-hint { color: var(--ui-text-muted); }
    /* Links staan de tabellen (accommodaties, activiteiten, betalingen): die kolom krijgt de meeste ruimte. */
    .detail-columns {
      display: grid;
      grid-template-columns: minmax(0, 3fr) minmax(0, 2fr);
      gap: 12px;
      align-items: start;
    }
    @media (max-width: 1100px) {
      .detail-columns { grid-template-columns: minmax(0, 1fr); }
    }
    .column {
      display: flex;
      flex-direction: column;
      gap: 12px;
      min-width: 0;
    }
    .detail-card { max-width: none; }
    .card-header-actions {
      display: flex;
      gap: 8px;
      margin-left: auto;
    }
    .row mat-form-field { flex: 1; }
    .kv-list .email { color: var(--theme-primary); }
    .kv-list .total { font-weight: 600; }
    .concept-note {
      margin: 8px 0 0;
      font-style: italic;
      color: var(--act-send);
    }
    .loading-inline {
      display: flex;
      justify-content: center;
      padding: 24px;
    }
    .accommodation-cell, .activity-cell {
      display: flex;
      align-items: center;
      gap: 8px;
    }
    .accommodation-icon, .activity-icon {
      flex: none;
      width: 20px;
      height: 20px;
      font-size: 20px;
      color: var(--theme-primary);
    }
    .accommodation-name, .activity-name { font-weight: 500; }
    .accommodation-supplier, .activity-type {
      font-size: 12px;
      color: var(--ui-text-muted);
    }
    .new-payment-form { padding: 16px 0; }
    .form-divider { margin-bottom: 16px; }
  `],
})
export class BookingDetailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private bookingService = inject(BookingService);
  private bookingLineService = inject(BookingLineService);
  private bookingActivityService = inject(BookingActivityService);
  private bookerService = inject(BookerService);
  private travelerService = inject(TravelerService);
  private molliePaymentService = inject(MolliePaymentService);
  private documentService = inject(DocumentService);
  private sentEmailService = inject(SentEmailService);
  authService = inject(AuthService);
  private dialog = inject(MatDialog);
  private snackBar = inject(MatSnackBar);
  private fb = inject(FormBuilder);
  private destroyRef = inject(DestroyRef);
  private translate = inject(TranslateService);
  private confirmService = inject(ConfirmService);
  private location = inject(Location);

  bookingId: string | null = null;
  /** In concept-modus: de gekozen hoofdboeker, nog niet gepersisteerd als boeking. */
  private conceptBookerId: string | null = null;

  newPaymentForm = this.fb.group({
    description: ['', Validators.required],
    amount: [null as number | null, [Validators.required, Validators.min(0.01)]],
  });

  isNew = signal(true);
  loading = signal(false);
  currentBooking = signal<Booking | null>(null);

  currentBookingNumber = signal('');
  /** Alleen inzien: geopend met ?readonly=true (inzien-icoon in de boekingenlijst); alle wijzig-knoppen zijn dan weg. */
  readOnly = signal(false);
  currentBookingStatus = signal('');
  currentFromDate = signal<string | null>(null);
  currentUntilDate = signal<string | null>(null);
  currentTotalSum = signal<number>(0);

  booker = signal<Booker | null>(null);
  travelers = signal<Traveler[]>([]);
  bookingLines = signal<BookingLine[]>([]);

  // Documents
  documents = signal<Document[]>([]);
  sentEmails = signal<SentEmail[]>([]);

  // Payments
  payments = signal<MolliePayment[]>([]);
  paymentsLoading = signal(false);
  showNewPaymentForm = signal(false);
  creatingPayment = signal(false);

  /** Huidige status per betaling (de laatste statusregel, gezet door Mollie). */
  paymentStatusMap = signal<Record<string, string>>({});

  // Booking Activities
  bookingActivities = signal<BookingActivity[]>([]);
  bookingActivityColumns = ['activity', 'period', 'totalPrice', 'activityActions'];

  bookingLineColumns = ['accommodation', 'period', 'price', 'actions'];
  travelerColumns = ['name', 'birthdate', 'actions'];
  paymentColumns = ['description', 'amount', 'status', 'dueDate', 'actions'];

  currentPaymentStatus(molliePaymentId: string): string {
    return this.paymentStatusMap()[molliePaymentId] ?? '';
  }

  sendingQuote = signal(false);
  private notificationsCard = viewChild(NotificationsCardComponent);

  /** Terugzetten kan vanaf Offerte, met BOOKING_STATUS_REVERT (zolang niets betaald is) of _PAID. */
  canRevert = computed(() => !this.isNew() && this.currentBookingStatus() !== 'aanvraag'
    && (this.can('BOOKING_STATUS_REVERT') || this.can('BOOKING_STATUS_REVERT_PAID')));
  /** Er is al iets betaald en de gebruiker mag dan niet terugzetten (alleen een manager). */
  revertBlocked = computed(() => Object.values(this.paymentStatusMap()).includes('paid') && !this.can('BOOKING_STATUS_REVERT_PAID'));
  canComplete = computed(() => !this.isNew() && this.currentBookingStatus() !== 'afgerond' && this.can('BOOKING_COMPLETE'));

  openRevertDialog() {
    const booking = this.currentBooking();
    if (!booking) return;
    const data: BookingStatusRevertDialogData = { booking };
    this.dialog.open(BookingStatusRevertDialogComponent, { data, width: '480px' })
      .afterClosed().pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((changed) => { if (changed) this.reloadBookingData(); });
  }

  async completeBooking() {
    if (!this.bookingId) return;
    if (!await this.confirmService.confirm(this.translate.instant('bookingStatus.completeConfirm'), {
      title: this.translate.instant('bookingStatus.complete'),
      confirmLabel: this.translate.instant('bookingStatus.complete'),
    })) return;
    this.bookingService.complete(this.bookingId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.reloadBookingData();
        this.snackBar.open(this.translate.instant('bookingStatus.completed'), this.translate.instant('common.close'), { duration: 3000 });
      },
      error: () => this.snackBar.open(this.translate.instant('bookingStatus.completeError'), this.translate.instant('common.close'), { duration: 5000 }),
    });
  }

  openStatusHistory() {
    if (!this.bookingId) return;
    const data: BookingStatusHistoryDialogData = { bookingId: this.bookingId, bookingNumber: this.currentBookingNumber() };
    this.dialog.open(BookingStatusHistoryDialogComponent, { data, width: '560px' });
  }

  /** Een offerte versturen kan bij een aanvraag, en opnieuw zolang de offerte nog niet bevestigd is. */
  canSendQuote = computed(() => !this.isNew() && this.can('QUOTE_SEND')
    && ['aanvraag', 'offerte'].includes(this.currentBookingStatus())
    && !this.currentBooking()?.quoteConfirmed);

  async sendQuote() {
    const email = this.booker()?.emailaddress;
    if (!this.bookingId || !email) return;
    const message = this.translate.instant(
      this.currentBookingStatus() === 'offerte' ? 'bookings.resendQuoteConfirm' : 'bookings.sendQuoteConfirm', { email });
    if (!await this.confirmService.confirm(message, {
      title: this.translate.instant('bookings.sendQuote'),
      confirmLabel: this.translate.instant('bookings.sendQuoteAction'),
    })) return;

    this.sendingQuote.set(true);
    this.bookingService.sendQuote(this.bookingId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.sendingQuote.set(false);
          this.reloadBookingData();
          this.loadDocuments();
          this.loadSentEmails();
          this.snackBar.open(this.translate.instant('bookings.quoteSent', { to: result.to }),
            this.translate.instant('common.close'), { duration: 4000 });
        },
        error: (err) => {
          this.sendingQuote.set(false);
          this.snackBar.open(this.translate.instant('bookings.quoteSendError', { message: err?.error?.message ?? '' }),
            this.translate.instant('common.close'), { duration: 8000 });
        },
      });
  }

  /** Een activiteit zonder tijden (00:00–00:00, bv. een ticket voor de hele dag) toont alleen de datum. */
  hasTimes(ba: BookingActivity): boolean {
    const from = ba.fromTime?.substring(0, 5);
    const until = ba.untilTime?.substring(0, 5);
    return !!from && !!until && !(from === '00:00' && until === '00:00');
  }

  /** Een wijzigende actie is alleen toegestaan met de authority én buiten alleen-inzien. */
  can(authority: string): boolean {
    return !this.readOnly() && this.authService.hasAuthority(authority);
  }

  ngOnInit() {
    const id = this.route.snapshot.paramMap.get('id');
    if (id && id !== 'new') {
      this.isNew.set(false);
      this.bookingId = id;
      this.readOnly.set(this.route.snapshot.queryParamMap.get('readonly') === 'true');
      this.loading.set(true);
      this.bookingService.getById(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (b) => {
          this.currentBooking.set(b);
          this.currentBookingNumber.set(b.bookingNumber);
          this.currentBookingStatus.set(b.bookingStatus);
          this.currentFromDate.set(b.fromDate ?? null);
          this.currentUntilDate.set(b.untilDate ?? null);
          this.currentTotalSum.set(b.totalSum ?? 0);
          this.loading.set(false);

          if (b.bookerId) {
            this.bookerService.getById(b.bookerId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
              next: (booker) => this.booker.set(booker),
            });
          }

          this.travelerService.getAll().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
            next: (travelers) => {
              this.travelers.set(travelers.filter((t) => t.bookingId === id));
            },
          });

          this.bookingLineService.getByBookingId(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
            next: (lines) => this.bookingLines.set(lines),
          });

          this.loadBookingActivities();
          this.loadPayments();
          this.loadDocuments();
          this.loadSentEmails();
        },
        error: () => {
          this.loading.set(false);
          this.snackBar.open(this.translate.instant('bookings.notFound'), this.translate.instant('common.close'), { duration: 3000 });
          this.router.navigate(['/bookings']);
        },
      });
    } else {
      // Concept-modus: nieuwe boeking met voorgevulde hoofdboeker (via query param).
      // Een boeking begint altijd bij een boeker; ontbreekt die (bv. bij handmatig
      // openen van /bookings/new), stuur dan terug naar het overzicht.
      const bookerId = this.route.snapshot.queryParamMap.get('bookerId');
      if (!bookerId) {
        this.snackBar.open(this.translate.instant('bookings.selectBookerFirst'), this.translate.instant('common.close'), { duration: 4000 });
        this.router.navigate(['/bookings']);
        return;
      }
      this.currentBookingStatus.set('aanvraag');
      this.conceptBookerId = bookerId;
      this.bookerService.getById(bookerId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (booker) => this.booker.set(booker),
      });
    }
  }

  /**
   * Zorgt dat er een gepersisteerde boeking is voordat een sub-actie (accommodatie,
   * reiziger, ...) wordt uitgevoerd. In concept-modus wordt — na bevestiging — de
   * boeking nu pas echt aangemaakt (met boekingnummer), waarna `proceed` draait.
   */
  private async ensureBookingPersisted(proceed: (bookingId: string) => void) {
    if (this.bookingId) {
      proceed(this.bookingId);
      return;
    }
    if (!this.conceptBookerId) return;
    if (!await this.confirmService.confirm(this.translate.instant('bookings.createConceptConfirm'))) return;

    this.bookingService.create({ bookerId: this.conceptBookerId, bookingStatus: 'aanvraag' })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (created) => {
          this.applyCreatedBooking(created);
          this.refreshBookerIfProspect();
          proceed(created.bookingId);
        },
        error: () => {
          this.snackBar.open(this.translate.instant('bookings.createError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
  }

  /**
   * De backend maakt een prospect ACTIVE zodra er een boeking voor hem wordt aangemaakt. Laad de boeker opnieuw,
   * zodat het scherm niet nog de oude status (en bv. de knop "Maak boeker") toont.
   */
  private refreshBookerIfProspect() {
    const booker = this.booker();
    if (booker?.status !== 'prospect') return;
    this.bookerService.getById(booker.bookerId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (fresh) => this.booker.set(fresh) });
  }

  /** Verwerkt de zojuist aangemaakte boeking: concept wordt een echte boeking. */
  private applyCreatedBooking(created: Booking) {
    this.bookingId = created.bookingId;
    this.currentBooking.set(created);
    this.currentBookingNumber.set(created.bookingNumber);
    this.currentBookingStatus.set(created.bookingStatus);
    this.currentFromDate.set(created.fromDate ?? null);
    this.currentUntilDate.set(created.untilDate ?? null);
    this.currentTotalSum.set(created.totalSum ?? 0);
    this.isNew.set(false);
    // Werk de URL bij naar de echte boeking zonder herladen.
    this.location.replaceState('/bookings/' + created.bookingId);
    this.snackBar.open(this.translate.instant('bookings.created'), this.translate.instant('common.close'), { duration: 3000 });
  }

  openBookingEditDialog() {
    if (!this.currentBooking()) return;

    const data: BookingEditDialogData = { booking: this.currentBooking()! };
    this.dialog.open(BookingEditDialogComponent, { data, width: '500px' })
      .afterClosed()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((result) => {
        if (result) {
          this.reloadBookingData();
        }
      });
  }

  onCreatePayment() {
    if (!this.bookingId || this.newPaymentForm.invalid) return;

    this.creatingPayment.set(true);
    const { description, amount } = this.newPaymentForm.value;

    this.molliePaymentService.create({
      description: description!,
      amount: amount!,
      currency: 'EUR',
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (payment) => {
        this.molliePaymentService.linkToBooking(this.bookingId!, payment.molliePaymentId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
          next: () => {
            this.creatingPayment.set(false);
            this.showNewPaymentForm.set(false);
            this.newPaymentForm.reset();
            this.snackBar.open(this.translate.instant('bookings.paymentAdded'), this.translate.instant('common.close'), { duration: 3000 });
            this.loadPayments();
          },
          error: () => {
            this.creatingPayment.set(false);
            this.snackBar.open(this.translate.instant('bookings.paymentLinkError'), this.translate.instant('common.close'), { duration: 5000 });
          },
        });
      },
      error: () => {
        this.creatingPayment.set(false);
        this.snackBar.open(this.translate.instant('bookings.paymentCreateError'), this.translate.instant('common.close'), { duration: 5000 });
      },
    });
  }

  /** Alleen-lezen weergave van een betaling met de volledige statushistorie, in een dialoog. */
  viewPayment(payment: MolliePayment) {
    this.dialog.open(MolliePaymentViewDialogComponent, {
      data: {
        payment,
        bookingNumber: this.currentBookingNumber(),
        canCorrect: this.can('PAYMENT_CORRECT'),
        currentBookingId: this.bookingId,
        canRelink: this.can('PAYMENT_RELINK'),
      },
      width: '640px',
      maxWidth: '95vw',
    }).afterClosed().pipe(takeUntilDestroyed(this.destroyRef)).subscribe((changed) => {
      if (changed) {
        // een correctie wijzigt de betaalstatus (en via de statusengine mogelijk de boekingsstatus en notificaties),
        // een herkoppeling haalt de betaling bij deze boeking weg
        this.loadPayments();
        this.reloadBookingData();
        this.notificationsCard()?.load();
      }
    });
  }

  openBookingLineDialog(line?: BookingLine) {
    this.ensureBookingPersisted((bookingId) => {
      const data: BookingLineDialogData = {
        bookingId,
        bookingLine: line,
        existingLines: this.bookingLines(),
      };

      const ref = this.dialog.open(BookingLineDialogComponent, { data, width: '500px' });
      ref.afterClosed()
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe((result) => {
          if (result || ref.componentInstance?.addedToList()) {
            this.reloadBookingData();
          }
        });
    });
  }

  /** Een e-mailtemplate samenvoegen met deze boeking en naar de hoofdboeker sturen. */
  openEmailDialog() {
    if (!this.bookingId) return;

    const data: EmailTemplatePreviewDialogData = {
      booking: { bookingId: this.bookingId, bookingNumber: this.currentBookingNumber() },
    };
    this.dialog.open(EmailTemplatePreviewDialogComponent, { data, width: '760px', maxWidth: '95vw' })
      .afterClosed().pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.loadSentEmails());
  }

  /** Een regel uit de tijdlijn openen: dezelfde dialogen als eerder, per soort. */
  viewTimelineItem(item: TimelineItem) {
    if (item.kind === 'document') this.viewDocument(item.source);
    else if (item.kind === 'payment') this.viewPayment(item.source);
    else this.viewSentEmail(item.source);
  }

  /** Een document kan achteraf alleen nog zichtbaar of onzichtbaar gemaakt worden in het boekerportaal. */
  editDocumentPortal(doc: Document) {
    this.dialog.open(DocumentPortalDialogComponent, { data: { document: doc }, width: '420px', maxWidth: '95vw' })
      .afterClosed().pipe(takeUntilDestroyed(this.destroyRef)).subscribe((saved) => {
        if (saved) this.loadDocuments();
      });
  }

  viewSentEmail(email: SentEmail) {
    this.dialog.open(SentEmailViewDialogComponent, {
      data: { email, canResend: this.can('EMAIL_SEND') },
      width: '760px',
      maxWidth: '95vw',
    }).afterClosed().pipe(takeUntilDestroyed(this.destroyRef)).subscribe((resent) => {
      if (resent) this.loadSentEmails();
    });
  }

  openBookerDialog() {
    if (!this.booker()) return;

    const data: BookerDialogData = { booker: this.booker()!, readOnly: false };
    this.dialog.open(BookerDialogComponent, { data, width: '760px', maxWidth: '95vw' })
      .afterClosed()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((result) => {
        if (result && this.booker()?.bookerId) {
          this.bookerService.getById(this.booker()!.bookerId)
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
              next: (booker) => this.booker.set(booker),
            });
        }
      });
  }

  async removeBooker() {
    if (!this.bookingId || !this.booker()) return;
    if (!await this.confirmService.confirm(this.translate.instant('bookings.removeBookerConfirm'))) return;

    // De hele boeking meesturen: een PUT vervangt alles (zonder status zou de server weigeren).
    this.bookingService.update(this.bookingId, { ...this.currentBooking()!, bookerId: null as unknown as string })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.booker.set(null);
          this.currentBooking.update(b => (b ? { ...b, bookerId: null as unknown as string } : b));
          this.snackBar.open(this.translate.instant('bookings.bookerRemoved'), this.translate.instant('common.close'), { duration: 3000 });
        },
        error: () => {
          this.snackBar.open(this.translate.instant('bookings.bookerRemoveError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
  }

  openBookerSelectDialog() {
    if (!this.bookingId) return;

    this.dialog.open(BookerSelectDialogComponent, { width: '500px' })
      .afterClosed()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((selectedBookerId: string | undefined) => {
        if (selectedBookerId) {
          this.bookingService.update(this.bookingId!, { ...this.currentBooking()!, bookerId: selectedBookerId })
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
              next: () => {
                this.currentBooking.update(b => (b ? { ...b, bookerId: selectedBookerId } : b));
                this.bookerService.getById(selectedBookerId)
                  .pipe(takeUntilDestroyed(this.destroyRef))
                  .subscribe({
                    next: (booker) => this.booker.set(booker),
                  });
                this.snackBar.open(this.translate.instant('bookings.bookerLinked'), this.translate.instant('common.close'), { duration: 3000 });
              },
              error: () => {
                this.snackBar.open(this.translate.instant('bookings.bookerLinkError'), this.translate.instant('common.close'), { duration: 5000 });
              },
            });
        }
      });
  }

  /**
   * Reiziger toevoegen. Heeft de boeking nog geen reizigers, dan eerst de vraag of de hoofdboeker
   * meereist (meestal wel): "ja" voegt de hoofdboeker als reiziger toe, "nee" opent het gewone
   * formulier en wegklikken doet niets.
   */
  addTraveler() {
    this.ensureBookingPersisted(async (bookingId) => {
      const booker = this.booker();
      if (booker && this.travelers().length === 0) {
        const bookerTravels = await this.confirmService.ask(
          this.translate.instant('bookings.bookerAsTravelerConfirm', { name: this.fullName(booker) }),
          {
            title: this.translate.instant('bookings.bookerAsTravelerTitle'),
            confirmLabel: this.translate.instant('bookings.bookerAsTravelerYes'),
            cancelLabel: this.translate.instant('bookings.bookerAsTravelerNo'),
          },
        );
        if (bookerTravels === undefined) return;
        if (bookerTravels) {
          this.addBookerAsTraveler(bookingId, booker);
          return;
        }
      }
      this.openTravelerForm(bookingId);
    });
  }

  openTravelerDialog(traveler?: Traveler) {
    this.ensureBookingPersisted((bookingId) => this.openTravelerForm(bookingId, traveler));
  }

  private openTravelerForm(bookingId: string, traveler?: Traveler) {
    const data: TravelerDialogData = { bookingId, traveler };
    this.dialog.open(TravelerDialogComponent, { data, width: '600px', maxWidth: '95vw' })
      .afterClosed()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((result) => {
        if (result) {
          this.reloadTravelers();
        }
      });
  }

  private addBookerAsTraveler(bookingId: string, booker: Booker) {
    this.travelerService.createFromBooker(bookingId, booker)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.snackBar.open(this.translate.instant('travelers.bookerAdded'), this.translate.instant('common.close'), { duration: 3000 });
          this.reloadTravelers();
        },
        error: () => {
          this.snackBar.open(this.translate.instant('travelers.saveError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
  }

  private fullName(person: { firstname: string; prefix?: string | null; lastname: string }): string {
    return `${person.firstname} ${person.prefix ?? ''} ${person.lastname}`.replace(/\s+/g, ' ').trim();
  }

  async deleteTraveler(traveler: Traveler) {
    const name = this.fullName(traveler);
    if (!await this.confirmService.confirmDelete(this.translate.instant('bookings.deleteConfirm', { name }))) return;

    this.travelerService.delete(traveler.travelerId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.snackBar.open(this.translate.instant('travelers.removed'), this.translate.instant('common.close'), { duration: 3000 });
          this.reloadTravelers();
        },
        error: () => {
          this.snackBar.open(this.translate.instant('travelers.removeError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
  }

  private reloadTravelers() {
    if (!this.bookingId) return;
    this.travelerService.getAll()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (travelers) => {
          this.travelers.set(travelers.filter((t) => t.bookingId === this.bookingId));
        },
      });
  }

  openDocumentUploadDialog() {
    if (!this.bookingId) return;

    const data: DocumentUploadDialogData = { bookingId: this.bookingId };
    this.dialog.open(DocumentUploadDialogComponent, { data, width: '500px' })
      .afterClosed()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((result) => {
        if (result) {
          this.loadDocuments();
        }
      });
  }

  viewDocument(doc: Document) {
    this.documentService.getContent(doc.documentId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (blob) => {
          const url = URL.createObjectURL(blob);
          window.open(url, '_blank');
        },
        error: () => {
          this.snackBar.open(this.translate.instant('documents.fetchError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
  }

  async deleteBookingLine(line: BookingLine) {
    if (!await this.confirmService.confirmDelete(this.translate.instant('bookings.deleteConfirm', { name: line.accommodationName }))) return;

    this.bookingLineService.delete(line.bookingLineId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.snackBar.open(this.translate.instant('bookings.accommodationRemoved'), this.translate.instant('common.close'), { duration: 3000 });
          this.reloadBookingData();
        },
        error: () => {
          this.snackBar.open(this.translate.instant('bookings.removeError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
  }

  openBookingActivityDialog(ba?: BookingActivity) {
    if (!this.bookingId) return;

    const data: BookingActivityDialogData = {
      bookingId: this.bookingId,
      bookingActivity: ba,
    };

    const ref = this.dialog.open(BookingActivityDialogComponent, { data, width: '500px' });
    ref.afterClosed()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((result) => {
        if (result || ref.componentInstance?.addedToList()) {
          this.loadBookingActivities();
          this.reloadBookingData();
        }
      });
  }

  async deleteBookingActivity(ba: BookingActivity) {
    if (!await this.confirmService.confirmDelete(this.translate.instant('bookings.deleteConfirm', { name: ba.activityName }))) return;

    this.bookingActivityService.delete(ba.bookingActivityId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.snackBar.open(this.translate.instant('bookingActivity.removed'), this.translate.instant('common.close'), { duration: 3000 });
          this.loadBookingActivities();
          this.reloadBookingData();
        },
        error: () => {
          this.snackBar.open(this.translate.instant('bookings.removeError'), this.translate.instant('common.close'), { duration: 5000 });
        },
      });
  }

  private loadBookingActivities() {
    if (!this.bookingId) return;

    this.bookingActivityService.getByBookingId(this.bookingId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (activities) => this.bookingActivities.set(activities),
        error: () => this.bookingActivities.set([]),
      });
  }

  reloadBookingData() {
    if (!this.bookingId) return;

    this.bookingService.getById(this.bookingId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (b) => {
          this.currentBooking.set(b);
          this.currentBookingNumber.set(b.bookingNumber);
          this.currentBookingStatus.set(b.bookingStatus);
          this.currentFromDate.set(b.fromDate ?? null);
          this.currentUntilDate.set(b.untilDate ?? null);
          this.currentTotalSum.set(b.totalSum ?? 0);
        },
      });

    this.bookingLineService.getByBookingId(this.bookingId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (lines) => this.bookingLines.set(lines),
      });
  }

  private loadPayments() {
    if (!this.bookingId || !this.authService.hasAuthority('PAYMENT_READ')) return;

    this.paymentsLoading.set(true);

    this.molliePaymentService.getBookingLinksByBookingId(this.bookingId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (links) => {
        if (links.length === 0) {
          this.payments.set([]);
          this.paymentsLoading.set(false);
          return;
        }

        const paymentRequests = links.map(link =>
          this.molliePaymentService.getById(link.molliePaymentId)
        );

        forkJoin(paymentRequests)
          .pipe(takeUntilDestroyed(this.destroyRef))
          .subscribe({
            next: (payments) => {
              this.payments.set(payments);
              this.paymentsLoading.set(false);
              this.loadPaymentStatuses(payments);
            },
            error: () => {
              this.payments.set([]);
              this.paymentsLoading.set(false);
            },
          });
      },
      error: () => {
        this.payments.set([]);
        this.paymentsLoading.set(false);
      },
    });
  }

  private loadSentEmails() {
    if (!this.bookingId || !this.authService.hasAuthority('BOOKING_READ')) return;
    this.sentEmailService.getByBookingId(this.bookingId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (emails) => this.sentEmails.set(emails),
        error: () => this.sentEmails.set([]),
      });
  }

  private loadDocuments() {
    if (!this.bookingId || !this.authService.hasAuthority('DOCUMENT_READ')) return;

    this.documentService.getByBookingId(this.bookingId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (docs) => this.documents.set(docs),
        error: () => this.documents.set([]),
      });
  }

  private loadPaymentStatuses(payments: MolliePayment[]) {
    const statusRequests = payments.map(p =>
      this.molliePaymentService.getStatusEntries(p.molliePaymentId)
    );
    if (statusRequests.length === 0) return;

    forkJoin(statusRequests)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (allEntries) => {
          const map: Record<string, string> = {};
          allEntries.forEach((entries, i) => {
            if (entries.length > 0) {
              map[payments[i].molliePaymentId] = entries[entries.length - 1].status?.toLowerCase() ?? '';
            }
          });
          this.paymentStatusMap.set(map);
        },
      });
  }

}
