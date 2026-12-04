import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { BankStatementService } from './bank-statement.service';
import { BookkeepingService } from './bookkeeping.service';
import { lastMonth } from './periods';
import { environment } from '../../../environments/environment';

/* Bankafschrift, rapportage en export: juiste URL's, methodes en parameters. */
describe('BankStatementService en BookkeepingService', () => {
  const api = environment.apiUrl;
  let bank: BankStatementService;
  let books: BookkeepingService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    bank = TestBed.inject(BankStatementService);
    books = TestBed.inject(BookkeepingService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('leest een bankafschrift in als multipart', () => {
    bank.upload(new File(['<xml/>'], 'afschrift.xml')).subscribe();
    const req = http.expectOne({ method: 'POST', url: `${api}/bank-statements` });
    expect(req.request.body instanceof FormData).toBeTrue();
    expect((req.request.body as FormData).get('file')).toBeTruthy();
    req.flush({});
  });

  it('haalt open en gekoppelde regels op, en koppelt, ontkoppelt en zet opzij', () => {
    bank.getOpen(true).subscribe();
    bank.getHandled().subscribe();
    const open = http.expectOne((r) => r.url === `${api}/bank-transactions` && r.params.get('status') === 'open');
    expect(open.request.params.get('includeIgnored')).toBe('true');
    http.expectOne((r) => r.url === `${api}/bank-transactions` && r.params.get('status') === 'handled').flush([]);
    open.flush([]);

    bank.linkable('t-1', 's-1').subscribe();
    expect(http.expectOne((r) => r.url === `${api}/bank-transactions/t-1/linkable`).request.params.get('supplierId')).toBe('s-1');

    bank.link('t-1', { installmentIds: ['i-1'] }).subscribe();
    expect(http.expectOne({ method: 'PUT', url: `${api}/bank-transactions/t-1/link` }).request.body.installmentIds).toEqual(['i-1']);
    bank.unlink('t-1').subscribe();
    http.expectOne({ method: 'PUT', url: `${api}/bank-transactions/t-1/unlink` }).flush({});
    bank.ignore('t-1', true).subscribe();
    http.expectOne({ method: 'PUT', url: `${api}/bank-transactions/t-1/ignore` }).flush({});
    bank.ignore('t-1', false).subscribe();
    http.expectOne({ method: 'PUT', url: `${api}/bank-transactions/t-1/unignore` }).flush({});
  });

  it('rapportage per leverancier en per periode', () => {
    books.bySupplier('2026-07-01', '2026-07-31').subscribe();
    books.byPeriod('2026-07-01', '2026-07-31').subscribe();
    const s = http.expectOne((r) => r.url === `${api}/reports/purchase/suppliers`);
    expect(s.request.params.get('from')).toBe('2026-07-01');
    expect(s.request.params.get('until')).toBe('2026-07-31');
    http.expectOne((r) => r.url === `${api}/reports/purchase/period`).flush({});
    s.flush({});
  });

  it('export: voorstel zonder en met periode, maken en downloaden', () => {
    books.preview().subscribe();
    expect(http.expectOne((r) => r.url === `${api}/accounting-exports/preview`).request.params.keys()).toEqual([]);
    books.preview('2026-07-01', '2026-07-31').subscribe();
    expect(http.expectOne((r) => r.url === `${api}/accounting-exports/preview`).request.params.get('until')).toBe('2026-07-31');
    books.createExport('2026-07-01', '2026-07-31').subscribe();
    expect(http.expectOne({ method: 'POST', url: `${api}/accounting-exports` }).request.body)
      .toEqual({ periodFrom: '2026-07-01', periodUntil: '2026-07-31' });
    books.download('e-1').subscribe();
    expect(http.expectOne(`${api}/accounting-exports/e-1/file`).request.responseType).toBe('blob');
  });

  it('vorige maand, ook over de jaargrens', () => {
    expect(lastMonth(new Date(2026, 11, 4))).toEqual({ from: '2026-11-01', until: '2026-11-30' });
    expect(lastMonth(new Date(2027, 0, 15))).toEqual({ from: '2026-12-01', until: '2026-12-31' });
    expect(lastMonth(new Date(2028, 2, 1))).toEqual({ from: '2028-02-01', until: '2028-02-29' });
  });
});
