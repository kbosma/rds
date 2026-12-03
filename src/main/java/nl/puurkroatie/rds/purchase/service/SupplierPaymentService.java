package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.BookingCostDto;

import java.util.UUID;

/** Betalingen aan leveranciers: het bewijs erbij, en een vergissing ongedaan maken. */
public interface SupplierPaymentService {

    /** Een bestand met het bewijs (bon, orderbevestiging, afschrift). */
    record Receipt(byte[] content, String fileName, String contentType) {
    }

    /** Zet (of vervangt) het bewijs bij een betaling. Geeft de inkooppost terug waar de betaling bij hoort. */
    BookingCostDto attachReceipt(UUID supplierPaymentId, Receipt receipt);

    Receipt receipt(UUID supplierPaymentId);

    /** Een handmatig vastgelegde betaling verwijderen (een vergissing). Geeft de inkooppost terug. */
    BookingCostDto delete(UUID supplierPaymentId);
}
