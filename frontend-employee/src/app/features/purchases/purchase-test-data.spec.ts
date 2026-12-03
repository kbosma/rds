import { BookingCost, Installment, PurchaseSummary } from '../../shared/models';

/* Testdata voor de inkoop-specs: één boeking met een regel en een bevestigde inkooppost met twee termijnen. */

export function installment(overrides: Partial<Installment> = {}): Installment {
  return {
    bookingCostInstallmentId: 'i-1', sequence: 1, kind: 'deposit', amount: 300, dueDate: '2026-12-17',
    awaitingInvoice: false, invoiceOffsetDays: null, releasedAt: null, releasedBy: null, cancelled: false,
    paidAmount: 0, status: 'open', overdue: false, payments: [], ...overrides,
  };
}

export function bookingCost(overrides: Partial<BookingCost> = {}): BookingCost {
  return {
    bookingCostId: 'c-1', bookingId: 'b-1', bookingLineId: 'l-1', bookingActivityId: null, supplierId: 's-1',
    supplierName: 'Hotel Adriatic', supplierListed: true, description: 'Hotel Adriatic', purchaseMethod: 'on_account',
    category: 'accommodatie', purchasePrice: 1000, priceStatus: 'confirmed', supplierReference: 'RES-1',
    confirmedAt: '2026-12-03T10:00:00', confirmedBy: 'u-1', defaultScheduleUsed: false, coverageAcknowledgedAt: null,
    coverageAcknowledgedBy: null, paidAmount: 0, openAmount: 1000,
    installments: [
      installment(),
      installment({ bookingCostInstallmentId: 'i-2', sequence: 2, kind: 'balance', amount: 700, dueDate: '2027-05-01' }),
    ],
    priceChanges: [], createdAt: '2026-12-03T09:00:00', tenantOrganization: 'o', ...overrides,
  };
}

export function summary(overrides: Partial<PurchaseSummary> = {}): PurchaseSummary {
  return {
    bookingId: 'b-1', salesTotal: 1500, purchaseTotal: 1000, paidToSuppliers: 0, openToSuppliers: 1000,
    overdueToSuppliers: 0, committedToSuppliers: 1000, receivedFromBooker: 450, margin: 500, marginPercentage: 33.3,
    bookerLight: 'orange', suppliersLight: 'orange', coverageLight: 'red',
    parts: [{
      type: 'line', partId: 'l-1', label: 'Hotel Adriatic', fromDate: '2027-06-01', untilDate: '2027-06-08',
      salesPrice: 1500, purchasePrice: 1000, paid: 0, open: 1000, margin: 500, light: 'orange',
      costs: [{
        bookingCostId: 'c-1', description: 'Hotel Adriatic', supplierName: 'Hotel Adriatic', purchaseMethod: 'on_account',
        category: 'accommodatie', purchasePrice: 1000, priceStatus: 'confirmed', paid: 0, open: 1000, light: 'orange', check: 'open',
      }],
    }],
    ...overrides,
  };
}
