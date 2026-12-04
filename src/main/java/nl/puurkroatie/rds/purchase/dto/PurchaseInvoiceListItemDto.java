package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Een inkoopfactuur in de lijst (§16). */
public record PurchaseInvoiceListItemDto(
        UUID purchaseInvoiceId,
        UUID supplierId,
        String supplierName,
        String invoiceNumber,
        LocalDate invoiceDate,
        LocalDate dueDate,
        BigDecimal totalAmount,
        PurchaseInvoiceStatus status,
        String fileName,
        LocalDateTime createdAt,
        UUID createdBy) {
}
