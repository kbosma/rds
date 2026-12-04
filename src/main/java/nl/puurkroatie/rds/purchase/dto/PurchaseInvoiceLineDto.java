package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.InvoiceLineMatch;

import java.math.BigDecimal;
import java.util.UUID;

/** Een regel van een inkoopfactuur, met de inkooppost waaraan hij gekoppeld is. */
public record PurchaseInvoiceLineDto(
        UUID purchaseInvoiceLineId,
        int sequence,
        UUID bookingCostId,
        InvoiceLineMatch matchedBy,
        String description,
        BigDecimal amount,
        boolean partial,
        UUID bookingId,
        String bookingNumber,
        String costDescription) {
}
