import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { BankStatementResult, BankTransaction, BankTransactionLink, LinkableInstallment } from '../../shared/models';

/** Afletteren met het bankafschrift (§9): camt.053 inlezen en de regels die nog gekoppeld moeten worden. */
@Injectable({ providedIn: 'root' })
export class BankStatementService {
  private http = inject(HttpClient);
  private readonly url = `${environment.apiUrl}/bank-transactions`;

  upload(file: File): Observable<BankStatementResult> {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<BankStatementResult>(`${environment.apiUrl}/bank-statements`, body);
  }

  getOpen(includeIgnored = false): Observable<BankTransaction[]> {
    return this.http.get<BankTransaction[]>(this.url, { params: { status: 'open', includeIgnored } });
  }

  getHandled(): Observable<BankTransaction[]> {
    return this.http.get<BankTransaction[]>(this.url, { params: { status: 'handled' } });
  }

  linkable(id: string, supplierId: string): Observable<LinkableInstallment[]> {
    return this.http.get<LinkableInstallment[]>(`${this.url}/${id}/linkable`, { params: { supplierId } });
  }

  link(id: string, link: BankTransactionLink): Observable<BankTransaction> {
    return this.http.put<BankTransaction>(`${this.url}/${id}/link`, link);
  }

  unlink(id: string): Observable<BankTransaction> {
    return this.http.put<BankTransaction>(`${this.url}/${id}/unlink`, null);
  }

  ignore(id: string, ignored: boolean): Observable<BankTransaction> {
    return this.http.put<BankTransaction>(`${this.url}/${id}/${ignored ? 'ignore' : 'unignore'}`, null);
  }
}
