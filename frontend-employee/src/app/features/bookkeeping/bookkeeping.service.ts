import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AccountingExport, AccountingExportPreview, PeriodReport, SupplierReport } from '../../shared/models';

/** Rapportage inkoop (§12.2, §12.3) en de export naar de boekhouding (§13.4). */
@Injectable({ providedIn: 'root' })
export class BookkeepingService {
  private http = inject(HttpClient);
  private readonly reports = `${environment.apiUrl}/reports/purchase`;
  private readonly exports = `${environment.apiUrl}/accounting-exports`;

  bySupplier(from: string, until: string): Observable<SupplierReport> {
    return this.http.get<SupplierReport>(`${this.reports}/suppliers`, { params: { from, until } });
  }

  byPeriod(from: string, until: string): Observable<PeriodReport> {
    return this.http.get<PeriodReport>(`${this.reports}/period`, { params: { from, until } });
  }

  getExports(): Observable<AccountingExport[]> {
    return this.http.get<AccountingExport[]>(this.exports);
  }

  /** Zonder periode: de voorgestelde (na de vorige export tot het einde van de vorige maand). */
  preview(from?: string, until?: string): Observable<AccountingExportPreview> {
    const params: Record<string, string> = {};
    if (from) params['from'] = from;
    if (until) params['until'] = until;
    return this.http.get<AccountingExportPreview>(`${this.exports}/preview`, { params });
  }

  createExport(periodFrom: string, periodUntil: string): Observable<AccountingExport> {
    return this.http.post<AccountingExport>(this.exports, { periodFrom, periodUntil });
  }

  download(id: string): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.exports}/${id}/file`, { responseType: 'blob', observe: 'response' });
  }
}
