package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.SupplierPaymentMethod;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Het deel van een betaling dat bij één termijn hoort.
 *
 * @param amount         het deel voor dit termijn
 * @param paymentAmount  het hele bedrag van de betaling (kan over meerdere termijnen verdeeld zijn)
 */
public record PaymentAllocationDto(
        UUID supplierPaymentId,
        BigDecimal amount,
        BigDecimal paymentAmount,
        LocalDate paymentDate,
        SupplierPaymentMethod paymentMethod,
        SupplierPaymentStatus status,
        String note,
        String receiptFileName,
        /** De betaalrun waarin deze overboeking zit; leeg bij een handmatig vastgelegde betaling. */
        UUID paymentBatchId,
        LocalDateTime createdAt,
        UUID createdBy) {
}
