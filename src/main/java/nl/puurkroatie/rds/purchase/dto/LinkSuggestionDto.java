package nl.puurkroatie.rds.purchase.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Een voorstel om een afschrijving te koppelen (§9): aan een verstuurde overboeking uit een betaalrun met hetzelfde
 * bedrag, of aan de vrijgegeven termijnen van een goedgekeurde factuur (herkend aan IBAN en bedrag, of aan het
 * factuurnummer in de omschrijving). Een medewerker bevestigt altijd.
 */
public record LinkSuggestionDto(
        Kind kind,
        UUID supplierId,
        String supplierName,
        BigDecimal amount,
        UUID supplierPaymentId,
        UUID paymentBatchId,
        LocalDate executionDate,
        UUID purchaseInvoiceId,
        String invoiceNumber,
        List<UUID> installmentIds) {

    public enum Kind {
        PAYMENT, INVOICE;

        @com.fasterxml.jackson.annotation.JsonValue
        public String toValue() {
            return name().toLowerCase();
        }
    }
}
