import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { OrganizationBankAccount, SupplierBank, SupplierBankChange, SupplierBankChangeRequest } from '../../shared/models';

/** Bankgegevens: het IBAN van een leverancier (met goedkeuring, §11.3) en de eigen betaalrekeningen (§7.5). */
@Injectable({ providedIn: 'root' })
export class BankService {
  private http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  getSupplierBank(supplierId: string): Observable<SupplierBank> {
    return this.http.get<SupplierBank>(`${this.api}/suppliers/${supplierId}/bank`);
  }

  requestChange(supplierId: string, request: SupplierBankChangeRequest): Observable<SupplierBank> {
    return this.http.put<SupplierBank>(`${this.api}/suppliers/${supplierId}/bank`, request);
  }

  pendingChanges(): Observable<SupplierBankChange[]> {
    return this.http.get<SupplierBankChange[]>(`${this.api}/supplier-bank-changes`);
  }

  approveChange(changeId: string): Observable<SupplierBank> {
    return this.http.put<SupplierBank>(`${this.api}/supplier-bank-changes/${changeId}/approve`, null);
  }

  rejectChange(changeId: string): Observable<SupplierBank> {
    return this.http.put<SupplierBank>(`${this.api}/supplier-bank-changes/${changeId}/reject`, null);
  }

  getAccounts(): Observable<OrganizationBankAccount[]> {
    return this.http.get<OrganizationBankAccount[]>(`${this.api}/organization-bank-accounts`);
  }

  createAccount(account: OrganizationBankAccount): Observable<OrganizationBankAccount> {
    return this.http.post<OrganizationBankAccount>(`${this.api}/organization-bank-accounts`, account);
  }

  updateAccount(id: string, account: OrganizationBankAccount): Observable<OrganizationBankAccount> {
    return this.http.put<OrganizationBankAccount>(`${this.api}/organization-bank-accounts/${id}`, account);
  }

  deleteAccount(id: string): Observable<void> {
    return this.http.delete<void>(`${this.api}/organization-bank-accounts/${id}`);
  }
}
