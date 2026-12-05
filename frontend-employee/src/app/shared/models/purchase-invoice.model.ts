/**
 * Inkoopfacturen, betaalruns en bankgegevens (docs/voorstel-leveranciersbetalingen.md, fase 2). Alle bedragen in
 * euro's, inclusief btw.
 */
import { CostCategory, InstallmentKind } from './purchase.model';

export type PurchaseInvoiceStatus = 'received' | 'ready' | 'approved' | 'rejected';
export type InvoiceLineMatch = 'selected' | 'automatic' | 'new_cost';
export type PaymentBatchStatus = 'draft' | 'approved' | 'file_created' | 'completed' | 'cancelled';
export type SupplierPaymentStatus = 'prepared' | 'sent' | 'paid' | 'failed';
export type BankChangeStatus = 'pending' | 'approved' | 'rejected';
export type SkipReason = 'non_euro' | 'no_iban' | 'non_sepa' | 'iban_waiting' | 'credit_balance';

export const PURCHASE_INVOICE_STATUSES: PurchaseInvoiceStatus[] = ['received', 'ready', 'approved', 'rejected'];

export interface PurchaseInvoiceListItem {
  purchaseInvoiceId: string;
  supplierId: string;
  supplierName: string;
  invoiceNumber: string;
  invoiceDate: string;
  dueDate: string | null;
  totalAmount: number;
  status: PurchaseInvoiceStatus;
  fileName: string | null;
  createdAt: string;
  createdBy: string | null;
}

export interface PurchaseInvoiceLine {
  purchaseInvoiceLineId: string;
  sequence: number;
  bookingCostId: string | null;
  matchedBy: InvoiceLineMatch | null;
  description: string | null;
  amount: number;
  partial: boolean;
  bookingId: string | null;
  bookingNumber: string | null;
  costDescription: string | null;
}

export interface InvoiceCostCheck {
  bookingCostId: string;
  bookingId: string | null;
  bookingNumber: string | null;
  description: string;
  agreedPrice: number;
  invoicedBefore: number;
  invoicedNow: number;
  finalInvoice: boolean;
  difference: number;
  toleranceLimit: number;
  aboveTolerance: boolean;
  createdFromInvoice: boolean;
}

export interface PurchaseInvoice extends PurchaseInvoiceListItem {
  lines: PurchaseInvoiceLine[];
  linesTotal: number;
  difference: number;
  checks: InvoiceCostCheck[];
  /** Een afwijking boven de tolerantie: een ander dan de invoerder keurt goed. */
  secondPersonNeeded: boolean;
  canSubmit: boolean;
  enteredBy: string | null;
  submittedAt: string | null;
  submittedBy: string | null;
  approvedAt: string | null;
  approvedBy: string | null;
  rejectionReason: string | null;
}

export interface InvoiceNewCost {
  bookingId: string;
  bookingLineId?: string | null;
  bookingActivityId?: string | null;
  category?: CostCategory | null;
  description?: string | null;
}

export interface PurchaseInvoiceLineSave {
  bookingCostId?: string | null;
  newCost?: InvoiceNewCost | null;
  description?: string | null;
  amount: number;
  partial?: boolean;
}

export interface PurchaseInvoiceSave {
  supplierId: string;
  invoiceNumber: string;
  invoiceDate: string;
  dueDate?: string | null;
  totalAmount: number;
  lines: PurchaseInvoiceLineSave[];
}

/** Een inkooppost die nog (deels) gefactureerd moet worden: een regel om aan te vinken. */
export interface OpenCost {
  bookingCostId: string;
  bookingId: string | null;
  bookingNumber: string | null;
  fromDate: string | null;
  untilDate: string | null;
  names: string[];
  travelerCount: number;
  description: string;
  supplierReference: string | null;
  supplierId: string | null;
  supplierName: string | null;
  agreedPrice: number;
  alreadyInvoiced: number;
  toInvoice: number;
  confirmed: boolean;
}

export interface OpenCostQuery {
  supplierId: string;
  from?: string | null;
  until?: string | null;
  q?: string | null;
  otherSuppliers?: boolean;
  invoiceId?: string | null;
}

export interface OrganizationBankAccount {
  organizationBankAccountId: string | null;
  iban: string;
  bic: string | null;
  accountHolder: string;
  isDefault: boolean;
}

export interface SupplierBankChange {
  supplierBankChangeId: string;
  supplierId: string;
  supplierName: string;
  oldIban: string | null;
  newIban: string;
  oldBic: string | null;
  newBic: string | null;
  oldAccountHolder: string | null;
  newAccountHolder: string;
  phoneVerifiedBy: string | null;
  phoneVerifiedAt: string | null;
  status: BankChangeStatus;
  approvedBy: string | null;
  approvedAt: string | null;
  effectiveFrom: string | null;
}

export interface SupplierBank {
  supplierId: string;
  iban: string | null;
  bic: string | null;
  accountHolderName: string | null;
  effectiveFrom: string | null;
  /** Het IBAN is net gewijzigd en wordt pas na de wachttijd gebruikt. */
  waiting: boolean;
  nonEuro: boolean;
  pendingChange: SupplierBankChange | null;
  history: SupplierBankChange[];
  secondPersonNeeded: boolean;
}

export interface SupplierBankChangeRequest {
  iban: string;
  bic?: string | null;
  accountHolderName: string;
  phoneVerified: boolean;
}

export interface PaymentBatchCreate {
  payUntilDate: string;
  executionDate?: string | null;
  organizationBankAccountId?: string | null;
}

export interface PaymentBatchListItem {
  paymentBatchId: string;
  payUntilDate: string;
  executionDate: string;
  bankAccountIban: string;
  status: PaymentBatchStatus;
  paymentCount: number;
  totalAmount: number;
  createdAt: string;
  createdBy: string | null;
  approvedAt: string | null;
  approvedBy: string | null;
}

export interface PaymentBatchItem {
  bookingCostInstallmentId: string;
  bookingCostId: string;
  bookingId: string | null;
  bookingNumber: string | null;
  description: string;
  supplierReference: string | null;
  kind: InstallmentKind;
  dueDate: string;
  amount: number;
  /** De boeker heeft (nog) minder betaald dan we aan leveranciers kwijt zijn (§12.4). */
  coverageRed: boolean;
}

export interface PaymentBatchPayment {
  supplierPaymentId: string;
  supplierId: string;
  supplierName: string;
  iban: string;
  accountHolder: string;
  amount: number;
  status: SupplierPaymentStatus;
  paymentDate: string | null;
  endToEndId: string;
  remittanceInfo: string;
  ibanRecentlyChanged: boolean;
  items: PaymentBatchItem[];
}

export interface PaymentBatchSkipped {
  supplierId: string;
  supplierName: string;
  amount: number;
  reason: SkipReason;
}

export interface PaymentBatch {
  paymentBatchId: string;
  payUntilDate: string;
  executionDate: string;
  organizationBankAccountId: string;
  bankAccountIban: string;
  bankAccountHolder: string;
  status: PaymentBatchStatus;
  totalAmount: number;
  payments: PaymentBatchPayment[];
  skipped: PaymentBatchSkipped[];
  secondPersonNeeded: boolean;
  createdAt: string;
  createdBy: string | null;
  approvedAt: string | null;
  approvedBy: string | null;
  fileCreatedAt: string | null;
  fileCreatedBy: string | null;
}

export interface PaymentMark {
  paymentDate?: string | null;
  note?: string | null;
}
