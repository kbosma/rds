import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { environment } from '../../../environments/environment';
import { PurchaseInvoiceService } from './purchase-invoice.service';
import { BankService } from './bank.service';
import { PaymentBatchService } from '../payment-batches/payment-batch.service';

/* De API's van fase 2: inkoopfacturen, open posten, betaalruns en bankgegevens. */
describe('Fase 2-services', () => {
  const api = environment.apiUrl;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('PurchaseInvoiceService: lijst met statusfilter, opslaan en de stappen', () => {
    const s = TestBed.inject(PurchaseInvoiceService);
    s.getAll('ready').subscribe();
    s.getAll().subscribe();
    s.create({ supplierId: 's-1', invoiceNumber: 'F1', invoiceDate: '2026-12-01', totalAmount: 10, lines: [] }).subscribe();
    s.update('i-1', { supplierId: 's-1', invoiceNumber: 'F1', invoiceDate: '2026-12-01', totalAmount: 10, lines: [] }).subscribe();
    s.submit('i-1').subscribe();
    s.approve('i-1').subscribe();
    s.reject('i-1', 'te hoog').subscribe();
    s.delete('i-1').subscribe();

    expect(http.expectOne((r) => r.url === `${api}/purchase-invoices` && r.params.get('status') === 'ready').request.method).toBe('GET');
    expect(http.expectOne((r) => r.url === `${api}/purchase-invoices` && r.method === 'GET' && !r.params.has('status'))).toBeTruthy();
    http.expectOne({ method: 'POST', url: `${api}/purchase-invoices` });
    http.expectOne({ method: 'PUT', url: `${api}/purchase-invoices/i-1` });
    http.expectOne({ method: 'PUT', url: `${api}/purchase-invoices/i-1/ready` });
    http.expectOne({ method: 'PUT', url: `${api}/purchase-invoices/i-1/approve` });
    expect(http.expectOne({ method: 'PUT', url: `${api}/purchase-invoices/i-1/reject` }).request.body).toEqual({ reason: 'te hoog' });
    http.expectOne({ method: 'DELETE', url: `${api}/purchase-invoices/i-1` });
  });

  it('PurchaseInvoiceService: open posten met alleen de ingevulde parameters', () => {
    const s = TestBed.inject(PurchaseInvoiceService);
    s.openCosts({ supplierId: 's-1', from: '2026-10-01', until: null, q: ' jans ', otherSuppliers: true, invoiceId: 'i-1' }).subscribe();
    const req = http.expectOne((r) => r.url === `${api}/booking-costs/open`);
    expect(req.request.params.get('supplierId')).toBe('s-1');
    expect(req.request.params.get('from')).toBe('2026-10-01');
    expect(req.request.params.has('until')).toBeFalse();
    expect(req.request.params.get('q')).toBe('jans');
    expect(req.request.params.get('otherSuppliers')).toBe('true');
    expect(req.request.params.get('invoiceId')).toBe('i-1');
  });

  it('PaymentBatchService: maken, uithalen, goedkeuren, bestand en betaald', () => {
    const s = TestBed.inject(PaymentBatchService);
    s.create({ payUntilDate: '2026-12-10' }).subscribe();
    s.removePayment('b-1', 'p-1').subscribe();
    s.removeInstallment('b-1', 'p-1', 'i-1').subscribe();
    s.approve('b-1').subscribe();
    s.pain001('b-1').subscribe();
    s.markPaid('b-1', 'p-1', {}).subscribe();
    s.markFailed('b-1', 'p-1', {}).subscribe();
    s.markAllPaid('b-1', {}).subscribe();
    s.cancel('b-1').subscribe();

    http.expectOne({ method: 'POST', url: `${api}/payment-batches` });
    http.expectOne({ method: 'DELETE', url: `${api}/payment-batches/b-1/payments/p-1` });
    http.expectOne({ method: 'DELETE', url: `${api}/payment-batches/b-1/payments/p-1/installments/i-1` });
    http.expectOne({ method: 'PUT', url: `${api}/payment-batches/b-1/approve` });
    expect(http.expectOne({ method: 'GET', url: `${api}/payment-batches/b-1/pain001` }).request.responseType).toBe('blob');
    http.expectOne({ method: 'PUT', url: `${api}/payment-batches/b-1/payments/p-1/paid` });
    http.expectOne({ method: 'PUT', url: `${api}/payment-batches/b-1/payments/p-1/failed` });
    http.expectOne({ method: 'PUT', url: `${api}/payment-batches/b-1/paid` });
    http.expectOne({ method: 'PUT', url: `${api}/payment-batches/b-1/cancel` });
  });

  it('BankService: IBAN van een leverancier en eigen rekeningen', () => {
    const s = TestBed.inject(BankService);
    s.getSupplierBank('s-1').subscribe();
    s.requestChange('s-1', { iban: 'NL91ABNA0417164300', accountHolderName: 'X', phoneVerified: true }).subscribe();
    s.approveChange('c-1').subscribe();
    s.rejectChange('c-1').subscribe();
    s.getAccounts().subscribe();
    s.deleteAccount('a-1').subscribe();

    http.expectOne({ method: 'GET', url: `${api}/suppliers/s-1/bank` });
    expect(http.expectOne({ method: 'PUT', url: `${api}/suppliers/s-1/bank` }).request.body.phoneVerified).toBeTrue();
    http.expectOne({ method: 'PUT', url: `${api}/supplier-bank-changes/c-1/approve` });
    http.expectOne({ method: 'PUT', url: `${api}/supplier-bank-changes/c-1/reject` });
    http.expectOne({ method: 'GET', url: `${api}/organization-bank-accounts` });
    http.expectOne({ method: 'DELETE', url: `${api}/organization-bank-accounts/a-1` });
  });
});
