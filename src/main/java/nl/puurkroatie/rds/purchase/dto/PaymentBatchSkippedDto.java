package nl.puurkroatie.rds.purchase.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Een leverancier met vrijgegeven en vervallen termijnen die niet in de betaalrun zit.
 *
 * @param reason no_iban (geen IBAN), non_sepa (IBAN van buiten het SEPA-gebied), iban_waiting (nieuw IBAN,
 *               wachttijd loopt), non_euro (betaalt niet in euro) of credit_balance (per saldo een tegoed: blijft staan)
 */
public record PaymentBatchSkippedDto(UUID supplierId, String supplierName, BigDecimal amount, String reason) {
}
