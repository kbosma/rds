package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.SupplierPaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Eén overboeking in een betaalrun: aan één leverancier, voor een of meer termijnen (creditnota's verrekend).
 *
 * @param ibanRecentlyChanged het IBAN van de leverancier is in de laatste 30 dagen gewijzigd (§11.3)
 */
public record PaymentBatchPaymentDto(
        UUID supplierPaymentId,
        UUID supplierId,
        String supplierName,
        String iban,
        String accountHolder,
        BigDecimal amount,
        SupplierPaymentStatus status,
        LocalDate paymentDate,
        String endToEndId,
        String remittanceInfo,
        boolean ibanRecentlyChanged,
        List<PaymentBatchItemDto> items) {
}
