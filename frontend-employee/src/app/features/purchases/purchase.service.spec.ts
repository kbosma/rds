import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { PurchaseService } from './purchase.service';
import { environment } from '../../../environments/environment';

/* De inkoop-API: juiste URL's, methodes, query-parameters en het uitpakken van het betaalschema. */
describe('PurchaseService', () => {
  const api = environment.apiUrl;
  let service: PurchaseService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(PurchaseService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('haalt de inkoopposten en het overzicht van een boeking op', () => {
    service.getByBooking('b-1').subscribe();
    service.getSummary('b-1').subscribe();
    const list = http.expectOne((r) => r.url === `${api}/booking-costs`);
    expect(list.request.params.get('bookingId')).toBe('b-1');
    expect(list.request.method).toBe('GET');
    http.expectOne(`${api}/bookings/b-1/purchase-summary`).flush({});
    list.flush([]);
  });

  it('maakt, wijzigt en verwijdert een inkooppost', () => {
    service.create({ bookingId: 'b-1', description: 'Hotel', purchaseMethod: 'on_account', purchasePrice: 100 }).subscribe();
    service.update('c-1', { description: 'Hotel', category: 'accommodatie', purchasePrice: 120 }).subscribe();
    service.delete('c-1').subscribe();
    expect(http.expectOne({ method: 'POST', url: `${api}/booking-costs` }).request.body.purchasePrice).toBe(100);
    expect(http.expectOne({ method: 'PUT', url: `${api}/booking-costs/c-1` }).request.body.purchasePrice).toBe(120);
    http.expectOne({ method: 'DELETE', url: `${api}/booking-costs/c-1` }).flush(null);
  });

  it('bevestigt met of zonder akkoord op de dekkingswaarschuwing', () => {
    service.coverageCheck('c-1').subscribe();
    service.confirm('c-1', true).subscribe();
    http.expectOne({ method: 'GET', url: `${api}/booking-costs/c-1/coverage-check` }).flush({});
    const confirm = http.expectOne((r) => r.method === 'PUT' && r.url === `${api}/booking-costs/c-1/confirm`);
    expect(confirm.request.params.get('acknowledgeCoverage')).toBe('true');
    confirm.flush({});
  });

  it('termijnen: wijzigen, vrijgeven en een betaling vastleggen', () => {
    service.updateInstallment('i-1', { dueDate: '2026-12-31', amount: 50 }).subscribe();
    service.releaseInstallment('i-1').subscribe();
    service.registerPayment('i-1', { amount: 50, paymentDate: '2026-12-03' }).subscribe();
    http.expectOne({ method: 'PUT', url: `${api}/booking-cost-installments/i-1` }).flush({});
    http.expectOne({ method: 'PUT', url: `${api}/booking-cost-installments/i-1/release` }).flush({});
    http.expectOne({ method: 'POST', url: `${api}/booking-cost-installments/i-1/payments` }).flush({});
  });

  it('betalingen: bon toevoegen (multipart), bon ophalen (blob) en verwijderen', () => {
    const file = new File(['x'], 'bon.pdf', { type: 'application/pdf' });
    service.attachReceipt('p-1', file).subscribe();
    service.receipt('p-1').subscribe((blob) => expect(blob).toEqual(jasmine.any(Blob)));
    service.deletePayment('p-1').subscribe();
    const upload = http.expectOne({ method: 'PUT', url: `${api}/supplier-payments/p-1/receipt` });
    expect((upload.request.body as FormData).get('file')).toEqual(file);
    upload.flush({});
    const download = http.expectOne({ method: 'GET', url: `${api}/supplier-payments/p-1/receipt` });
    expect(download.request.responseType).toBe('blob');
    download.flush(new Blob(['x']));
    http.expectOne({ method: 'DELETE', url: `${api}/supplier-payments/p-1` }).flush({});
  });

  it('betaalschema: pakt de regels uit en stuurt ze ingepakt terug', () => {
    const rules = [{ percentage: 30, anchor: 'confirmation' as const, offsetDays: 14 }, { percentage: null, anchor: 'arrival' as const, offsetDays: -30 }];
    let loaded: unknown;
    let saved: unknown;
    service.getPaymentRules('s-1').subscribe((r) => (loaded = r));
    service.savePaymentRules('s-1', rules).subscribe((r) => (saved = r));
    http.expectOne({ method: 'GET', url: `${api}/suppliers/s-1/payment-rules` }).flush({ rules });
    const put = http.expectOne({ method: 'PUT', url: `${api}/suppliers/s-1/payment-rules` });
    expect(put.request.body).toEqual({ rules });
    put.flush({ rules });
    expect(loaded).toEqual(rules);
    expect(saved).toEqual(rules);
  });
});
