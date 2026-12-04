import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { PaymentBatch, PaymentBatchCreate, PaymentBatchListItem, PaymentMark } from '../../shared/models';

/** Betaalruns (§7): verzamelen, controleren, goedkeuren (vier ogen) en het betaalbestand (pain.001). */
@Injectable({ providedIn: 'root' })
export class PaymentBatchService {
  private http = inject(HttpClient);
  private readonly url = `${environment.apiUrl}/payment-batches`;

  getAll(): Observable<PaymentBatchListItem[]> {
    return this.http.get<PaymentBatchListItem[]>(this.url);
  }

  getById(id: string): Observable<PaymentBatch> {
    return this.http.get<PaymentBatch>(`${this.url}/${id}`);
  }

  create(batch: PaymentBatchCreate): Observable<PaymentBatch> {
    return this.http.post<PaymentBatch>(this.url, batch);
  }

  removePayment(id: string, paymentId: string): Observable<PaymentBatch> {
    return this.http.delete<PaymentBatch>(`${this.url}/${id}/payments/${paymentId}`);
  }

  removeInstallment(id: string, paymentId: string, installmentId: string): Observable<PaymentBatch> {
    return this.http.delete<PaymentBatch>(`${this.url}/${id}/payments/${paymentId}/installments/${installmentId}`);
  }

  approve(id: string): Observable<PaymentBatch> {
    return this.http.put<PaymentBatch>(`${this.url}/${id}/approve`, null);
  }

  /** Het betaalbestand; de eerste download maakt het en zet de overboekingen op verstuurd. */
  pain001(id: string): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.url}/${id}/pain001`, { responseType: 'blob', observe: 'response' });
  }

  cancel(id: string): Observable<PaymentBatch> {
    return this.http.put<PaymentBatch>(`${this.url}/${id}/cancel`, null);
  }

  markAllPaid(id: string, mark: PaymentMark): Observable<PaymentBatch> {
    return this.http.put<PaymentBatch>(`${this.url}/${id}/paid`, mark);
  }

  markPaid(id: string, paymentId: string, mark: PaymentMark): Observable<PaymentBatch> {
    return this.http.put<PaymentBatch>(`${this.url}/${id}/payments/${paymentId}/paid`, mark);
  }

  markFailed(id: string, paymentId: string, mark: PaymentMark): Observable<PaymentBatch> {
    return this.http.put<PaymentBatch>(`${this.url}/${id}/payments/${paymentId}/failed`, mark);
  }
}
