package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Een inkoopfactuur met haar regels en de controle (§6.2 stap 3): klopt het totaal, en wijkt een inkooppost af van de
 * afspraak?
 *
 * @param linesTotal         de regels samen
 * @param difference         totaalbedrag min de regels (0 = klopt)
 * @param checks             de controle per gekoppelde inkooppost
 * @param secondPersonNeeded of een ander dan wie de factuur invoerde moet goedkeuren (vier ogen, §11.2)
 * @param canSubmit          of de factuur klaar voor goedkeuring kan (alle regels gekoppeld, totaal klopt)
 */
public record PurchaseInvoiceDto(
        UUID purchaseInvoiceId,
        UUID supplierId,
        String supplierName,
        String invoiceNumber,
        LocalDate invoiceDate,
        LocalDate dueDate,
        BigDecimal totalAmount,
        PurchaseInvoiceStatus status,
        String fileName,
        List<PurchaseInvoiceLineDto> lines,
        BigDecimal linesTotal,
        BigDecimal difference,
        List<InvoiceCostCheckDto> checks,
        boolean secondPersonNeeded,
        boolean canSubmit,
        UUID enteredBy,
        LocalDateTime submittedAt,
        UUID submittedBy,
        LocalDateTime approvedAt,
        UUID approvedBy,
        String rejectionReason,
        LocalDateTime createdAt,
        UUID createdBy) {
}
