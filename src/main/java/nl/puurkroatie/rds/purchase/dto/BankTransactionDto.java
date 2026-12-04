package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.BankTransactionMatch;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Een regel van het bankafschrift (§9). Bij een open regel staan er voorstellen bij om te koppelen, en de leverancier
 * die bij het IBAN van de tegenpartij hoort.
 *
 * @param amount negatief = afschrijving, positief = terugboeking
 */
public record BankTransactionDto(
        UUID bankTransactionId,
        LocalDate bookingDate,
        BigDecimal amount,
        String accountIban,
        String counterpartyIban,
        String counterpartyName,
        String description,
        String endToEndId,
        String fileName,
        BankTransactionMatch matchType,
        boolean ignored,
        LocalDateTime matchedAt,
        UUID matchedBy,
        UUID supplierPaymentId,
        UUID paymentBatchId,
        UUID supplierId,
        String supplierName,
        List<LinkSuggestionDto> suggestions) {
}
