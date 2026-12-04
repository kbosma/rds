/**
 * Inkoop (docs/voorstel-leveranciersbetalingen.md, fase 1): inkoopposten, termijnen, betalingen aan leveranciers en
 * het controle-overzicht per boeking. Alle bedragen in euro's, inclusief btw.
 */

export type PurchaseMethod = 'on_account' | 'direct' | 'none';
export type CostCategory = 'accommodatie' | 'tour' | 'excursie' | 'ticket' | 'transfer' | 'toeristenbelasting' | 'algemeen';
export type PriceStatus = 'estimated' | 'confirmed';
export type PaymentAnchor = 'confirmation' | 'arrival' | 'departure' | 'end_of_month' | 'invoice_date';
export type InstallmentKind = 'deposit' | 'balance' | 'full' | 'cancellation_fee' | 'credit';
export type InstallmentStatus = 'open' | 'awaiting_invoice' | 'released' | 'in_payment_run' | 'partially_paid' | 'paid' | 'cancelled';
export type SupplierPaymentMethod = 'transfer' | 'credit_card' | 'ideal' | 'pin' | 'cash' | 'advanced';
export type PriceChangeReason = 'invoice' | 'paid_amount' | 'manual';
export type TrafficLight = 'green' | 'orange' | 'red';
export type CostCheck = 'nothing_to_pay' | 'receipt_present' | 'receipt_missing' | 'not_confirmed' | 'paid' | 'overdue' | 'open';

export const PURCHASE_METHODS: PurchaseMethod[] = ['on_account', 'direct', 'none'];
export const COST_CATEGORIES: CostCategory[] =
  ['accommodatie', 'tour', 'excursie', 'ticket', 'transfer', 'toeristenbelasting', 'algemeen'];
export const PAYMENT_ANCHORS: PaymentAnchor[] = ['confirmation', 'arrival', 'departure', 'end_of_month', 'invoice_date'];
export const SUPPLIER_PAYMENT_METHODS: SupplierPaymentMethod[] = ['transfer', 'credit_card', 'ideal', 'pin', 'cash', 'advanced'];

export interface PaymentAllocation {
  supplierPaymentId: string;
  amount: number;
  paymentAmount: number;
  paymentDate: string | null;
  paymentMethod: SupplierPaymentMethod;
  status: string;
  note: string | null;
  receiptFileName: string | null;
  createdAt: string;
  createdBy: string | null;
}

export interface Installment {
  bookingCostInstallmentId: string;
  sequence: number;
  kind: InstallmentKind;
  amount: number;
  dueDate: string;
  awaitingInvoice: boolean;
  invoiceOffsetDays: number | null;
  releasedAt: string | null;
  releasedBy: string | null;
  cancelled: boolean;
  paidAmount: number;
  status: InstallmentStatus;
  overdue: boolean;
  payments: PaymentAllocation[];
}

export interface PriceChange {
  bookingCostPriceChangeId: string;
  oldPrice: number;
  newPrice: number;
  reason: PriceChangeReason;
  automatic: boolean;
  createdAt: string;
  createdBy: string | null;
}

export interface BookingCost {
  bookingCostId: string;
  bookingId: string | null;
  bookingLineId: string | null;
  bookingActivityId: string | null;
  supplierId: string | null;
  supplierName: string | null;
  supplierListed: boolean | null;
  description: string;
  purchaseMethod: PurchaseMethod;
  category: CostCategory;
  purchasePrice: number;
  priceStatus: PriceStatus;
  supplierReference: string | null;
  confirmedAt: string | null;
  confirmedBy: string | null;
  defaultScheduleUsed: boolean;
  coverageAcknowledgedAt: string | null;
  coverageAcknowledgedBy: string | null;
  paidAmount: number;
  openAmount: number;
  installments: Installment[];
  priceChanges: PriceChange[];
  createdAt: string;
  tenantOrganization: string;
}

export interface DirectPayment {
  paymentMethod: SupplierPaymentMethod;
  paymentDate: string;
  note?: string | null;
}

export interface BookingCostCreate {
  bookingId: string;
  bookingLineId?: string | null;
  bookingActivityId?: string | null;
  supplierId?: string | null;
  newSupplierName?: string | null;
  description: string;
  purchaseMethod: PurchaseMethod;
  category?: CostCategory | null;
  purchasePrice: number;
  supplierReference?: string | null;
  directPayment?: DirectPayment | null;
}

export interface BookingCostUpdate {
  supplierId?: string | null;
  newSupplierName?: string | null;
  description: string;
  category: CostCategory;
  purchasePrice: number;
  supplierReference?: string | null;
}

export interface PaymentRegistration {
  amount: number;
  paymentDate: string;
  paymentMethod?: SupplierPaymentMethod | null;
  note?: string | null;
}

export interface InstallmentUpdate {
  dueDate: string;
  amount: number;
}

export interface CoverageCheck {
  receivedFromBooker: number;
  paidToSuppliers: number;
  committedToSuppliers: number;
  thisCost: number;
  warning: boolean;
}

export interface SupplierPaymentRule {
  /** Leeg = "de rest" (alleen de laatste regel). */
  percentage: number | null;
  anchor: PaymentAnchor;
  offsetDays: number;
}

export interface PurchaseSummaryCost {
  bookingCostId: string;
  description: string;
  supplierName: string | null;
  purchaseMethod: PurchaseMethod;
  category: CostCategory;
  purchasePrice: number;
  priceStatus: PriceStatus;
  paid: number;
  open: number;
  light: TrafficLight;
  check: CostCheck;
}

export interface PurchaseSummaryPart {
  type: 'line' | 'activity' | 'booking';
  partId: string;
  label: string | null;
  fromDate: string | null;
  untilDate: string | null;
  salesPrice: number | null;
  purchasePrice: number;
  paid: number;
  open: number;
  margin: number | null;
  light: TrafficLight | null;
  costs: PurchaseSummaryCost[];
}

export interface PurchaseSummary {
  bookingId: string;
  salesTotal: number;
  purchaseTotal: number;
  paidToSuppliers: number;
  openToSuppliers: number;
  overdueToSuppliers: number;
  committedToSuppliers: number;
  receivedFromBooker: number;
  margin: number;
  marginPercentage: number | null;
  bookerLight: TrafficLight;
  suppliersLight: TrafficLight | null;
  coverageLight: TrafficLight;
  parts: PurchaseSummaryPart[];
}
