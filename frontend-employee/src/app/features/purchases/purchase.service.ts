import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  BookingCost, BookingCostCreate, BookingCostUpdate, CoverageCheck, InstallmentUpdate, PaymentRegistration,
  PurchaseSummary, SupplierPaymentRule,
} from '../../shared/models';

/** Inkoop vastleggen (fase 1): inkoopposten, termijnen, betalingen aan leveranciers en het controle-overzicht. */
@Injectable({ providedIn: 'root' })
export class PurchaseService {
  private http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  getByBooking(bookingId: string): Observable<BookingCost[]> {
    return this.http.get<BookingCost[]>(`${this.api}/booking-costs`, { params: new HttpParams().set('bookingId', bookingId) });
  }

  getSummary(bookingId: string): Observable<PurchaseSummary> {
    return this.http.get<PurchaseSummary>(`${this.api}/bookings/${bookingId}/purchase-summary`);
  }

  create(cost: BookingCostCreate): Observable<BookingCost> {
    return this.http.post<BookingCost>(`${this.api}/booking-costs`, cost);
  }

  update(id: string, cost: BookingCostUpdate): Observable<BookingCost> {
    return this.http.put<BookingCost>(`${this.api}/booking-costs/${id}`, cost);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.api}/booking-costs/${id}`);
  }

  coverageCheck(id: string): Observable<CoverageCheck> {
    return this.http.get<CoverageCheck>(`${this.api}/booking-costs/${id}/coverage-check`);
  }

  /** Bevestigen maakt de termijnen; {@code acknowledgeCoverage} na de dekkingswaarschuwing. */
  confirm(id: string, acknowledgeCoverage: boolean): Observable<BookingCost> {
    return this.http.put<BookingCost>(`${this.api}/booking-costs/${id}/confirm`, null,
      { params: new HttpParams().set('acknowledgeCoverage', acknowledgeCoverage) });
  }

  updateInstallment(id: string, update: InstallmentUpdate): Observable<BookingCost> {
    return this.http.put<BookingCost>(`${this.api}/booking-cost-installments/${id}`, update);
  }

  releaseInstallment(id: string): Observable<BookingCost> {
    return this.http.put<BookingCost>(`${this.api}/booking-cost-installments/${id}/release`, null);
  }

  registerPayment(installmentId: string, payment: PaymentRegistration): Observable<BookingCost> {
    return this.http.post<BookingCost>(`${this.api}/booking-cost-installments/${installmentId}/payments`, payment);
  }

  deletePayment(supplierPaymentId: string): Observable<BookingCost> {
    return this.http.delete<BookingCost>(`${this.api}/supplier-payments/${supplierPaymentId}`);
  }

  attachReceipt(supplierPaymentId: string, file: File): Observable<BookingCost> {
    const form = new FormData();
    form.append('file', file);
    return this.http.put<BookingCost>(`${this.api}/supplier-payments/${supplierPaymentId}/receipt`, form);
  }

  receipt(supplierPaymentId: string): Observable<Blob> {
    return this.http.get(`${this.api}/supplier-payments/${supplierPaymentId}/receipt`, { responseType: 'blob' });
  }

  getPaymentRules(supplierId: string): Observable<SupplierPaymentRule[]> {
    return this.http.get<{ rules: SupplierPaymentRule[] }>(`${this.api}/suppliers/${supplierId}/payment-rules`)
      .pipe(map((r) => r.rules));
  }

  savePaymentRules(supplierId: string, rules: SupplierPaymentRule[]): Observable<SupplierPaymentRule[]> {
    return this.http.put<{ rules: SupplierPaymentRule[] }>(`${this.api}/suppliers/${supplierId}/payment-rules`, { rules })
      .pipe(map((r) => r.rules));
  }
}
