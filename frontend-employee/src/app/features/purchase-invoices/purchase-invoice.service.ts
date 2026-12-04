import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  OpenCost, OpenCostQuery, PurchaseInvoice, PurchaseInvoiceListItem, PurchaseInvoiceSave, PurchaseInvoiceStatus,
} from '../../shared/models';

/** Inkoopfacturen (§6): invoeren door aan te vinken, controleren en goedkeuren. */
@Injectable({ providedIn: 'root' })
export class PurchaseInvoiceService {
  private http = inject(HttpClient);
  private readonly url = `${environment.apiUrl}/purchase-invoices`;

  getAll(status?: PurchaseInvoiceStatus | null): Observable<PurchaseInvoiceListItem[]> {
    const params = status ? new HttpParams().set('status', status) : undefined;
    return this.http.get<PurchaseInvoiceListItem[]>(this.url, { params });
  }

  getById(id: string): Observable<PurchaseInvoice> {
    return this.http.get<PurchaseInvoice>(`${this.url}/${id}`);
  }

  create(invoice: PurchaseInvoiceSave): Observable<PurchaseInvoice> {
    return this.http.post<PurchaseInvoice>(this.url, invoice);
  }

  update(id: string, invoice: PurchaseInvoiceSave): Observable<PurchaseInvoice> {
    return this.http.put<PurchaseInvoice>(`${this.url}/${id}`, invoice);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }

  attachFile(id: string, file: File): Observable<PurchaseInvoice> {
    const form = new FormData();
    form.append('file', file);
    return this.http.put<PurchaseInvoice>(`${this.url}/${id}/file`, form);
  }

  file(id: string): Observable<Blob> {
    return this.http.get(`${this.url}/${id}/file`, { responseType: 'blob' });
  }

  /** Klaar voor goedkeuring. */
  submit(id: string): Observable<PurchaseInvoice> {
    return this.http.put<PurchaseInvoice>(`${this.url}/${id}/ready`, null);
  }

  approve(id: string): Observable<PurchaseInvoice> {
    return this.http.put<PurchaseInvoice>(`${this.url}/${id}/approve`, null);
  }

  reject(id: string, reason: string | null): Observable<PurchaseInvoice> {
    return this.http.put<PurchaseInvoice>(`${this.url}/${id}/reject`, { reason });
  }

  /** De verwachte posten om aan te vinken: open inkoopposten van de leverancier, met zoekveld en periode. */
  openCosts(query: OpenCostQuery): Observable<OpenCost[]> {
    let params = new HttpParams().set('supplierId', query.supplierId);
    if (query.from) params = params.set('from', query.from);
    if (query.until) params = params.set('until', query.until);
    if (query.q?.trim()) params = params.set('q', query.q.trim());
    if (query.otherSuppliers) params = params.set('otherSuppliers', true);
    if (query.invoiceId) params = params.set('invoiceId', query.invoiceId);
    return this.http.get<OpenCost[]>(`${environment.apiUrl}/booking-costs/open`, { params });
  }
}
