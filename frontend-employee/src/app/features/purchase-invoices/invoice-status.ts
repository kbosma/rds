import { PaymentBatchStatus, PurchaseInvoiceStatus, SupplierPaymentStatus } from '../../shared/models';

/** Badge-kleur per status van een inkoopfactuur. */
export function invoiceStatusBadge(status: PurchaseInvoiceStatus): string {
  switch (status) {
    case 'approved': return 'badge-success';
    case 'rejected': return 'badge-danger';
    case 'ready': return 'badge-update';
    default: return 'badge-info';
  }
}

/** Badge-kleur per status van een betaalrun. */
export function batchStatusBadge(status: PaymentBatchStatus): string {
  switch (status) {
    case 'completed': return 'badge-success';
    case 'cancelled': return 'badge-neutral';
    case 'approved':
    case 'file_created': return 'badge-update';
    default: return 'badge-info';
  }
}

/** Badge-kleur per status van één overboeking in een betaalrun. */
export function paymentStatusBadge(status: SupplierPaymentStatus): string {
  switch (status) {
    case 'paid': return 'badge-success';
    case 'failed': return 'badge-danger';
    case 'sent': return 'badge-update';
    default: return 'badge-info';
  }
}
