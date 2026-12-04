package nl.puurkroatie.rds.purchase.dto;

import java.util.List;
import java.util.UUID;

/**
 * Een afschrijving koppelen (§9): aan een overboeking uit een betaalrun ({@code supplierPaymentId}), of aan termijnen
 * van één leverancier ({@code installmentIds}, op volgorde van verdelen). Precies één van de twee.
 */
public record BankTransactionLinkDto(UUID supplierPaymentId, List<UUID> installmentIds) {
}
