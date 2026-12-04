import { InstallmentKind } from './purchase.model';

/** Afletteren met het bankafschrift, rapportage inkoop en de export naar de boekhouding (fase 3). */

export type BankTransactionMatch = 'automatic' | 'payment' | 'installments' | 'reversal';

/** Wat het inlezen van een bankafschrift (camt.053) opleverde. */
export interface BankStatementResult {
  fileName: string | null;
  accountIbans: string[];
  lines: number;
  alreadyImported: number;
  skipped: number;
  paid: number;
  /** Stond al (met de hand) op betaald; de bank bevestigt het nu. */
  confirmed: number;
  reversed: number;
  toLink: number;
  reversedSuppliers: string[];
}

/** Een voorstel om een afschrijving te koppelen: een verstuurde overboeking of de termijnen van een factuur. */
export interface LinkSuggestion {
  kind: 'payment' | 'invoice';
  supplierId: string;
  supplierName: string;
  amount: number;
  supplierPaymentId: string | null;
  paymentBatchId: string | null;
  executionDate: string | null;
  purchaseInvoiceId: string | null;
  invoiceNumber: string | null;
  installmentIds: string[];
}

/** Een regel van het bankafschrift; negatief bedrag = afschrijving. */
export interface BankTransaction {
  bankTransactionId: string;
  bookingDate: string;
  amount: number;
  accountIban: string;
  counterpartyIban: string | null;
  counterpartyName: string | null;
  description: string | null;
  endToEndId: string | null;
  fileName: string | null;
  matchType: BankTransactionMatch | null;
  ignored: boolean;
  matchedAt: string | null;
  matchedBy: string | null;
  supplierPaymentId: string | null;
  paymentBatchId: string | null;
  supplierId: string | null;
  supplierName: string | null;
  suggestions: LinkSuggestion[];
}

export interface LinkableInstallment {
  bookingCostInstallmentId: string;
  bookingCostId: string;
  bookingId: string | null;
  bookingNumber: string | null;
  description: string;
  supplierReference: string | null;
  kind: InstallmentKind;
  dueDate: string;
  amount: number;
  payable: number;
  released: boolean;
}

/** Koppelen aan een overboeking uit een betaalrun, of aan termijnen (precies één van de twee). */
export interface BankTransactionLink {
  supplierPaymentId?: string | null;
  installmentIds?: string[];
}

export interface SupplierReportRow {
  supplierId: string | null;
  supplierName: string | null;
  costCount: number;
  agreed: number;
  invoiced: number;
  paid: number;
  open: number;
  overdue: number;
  invoiceAdjustments: number;
  invoiceAdjustmentAmount: number;
}

export interface SupplierReport {
  from: string;
  until: string;
  rows: SupplierReportRow[];
  total: SupplierReportRow;
}

export interface PeriodFigures {
  bookingCount: number;
  sold: number;
  received: number;
  purchased: number;
  paid: number;
  margin: number;
  marginPercentage: number | null;
}

export interface PeriodTrip {
  bookingId: string;
  bookingNumber: string;
  bookerName: string | null;
  departure: string | null;
  returnDate: string | null;
  sold: number;
  received: number;
  purchased: number;
  paid: number;
  margin: number;
  marginPercentage: number | null;
}

export interface PeriodReport {
  from: string;
  until: string;
  total: PeriodFigures;
  trips: PeriodTrip[];
}

export interface AccountingExport {
  accountingExportId: string;
  periodFrom: string;
  periodUntil: string;
  format: string;
  fileName: string;
  itemCount: number;
  correctionCount: number;
  createdAt: string;
  createdBy: string | null;
  createdByName: string | null;
}

export type ExportItemType = 'purchase_invoice' | 'supplier_payment' | 'booking' | 'booker_payment' | 'price_change';

export interface AccountingExportPreview {
  periodFrom: string;
  periodUntil: string;
  suggestedFrom: string;
  suggestedUntil: string;
  parts: { type: ExportItemType; newCount: number; correctionCount: number }[];
  itemCount: number;
  correctionCount: number;
}
