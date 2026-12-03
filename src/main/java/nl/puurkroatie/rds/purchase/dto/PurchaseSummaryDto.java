package nl.puurkroatie.rds.purchase.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Het controle-overzicht van één boeking (§12.1): per onderdeel verkoop, inkoop, betaald en marge, met stoplichten.
 * Alle bedragen inclusief btw; de marge is "marge (vóór btw)" (§12.5).
 */
public record PurchaseSummaryDto(
        UUID bookingId,
        BigDecimal salesTotal,
        BigDecimal purchaseTotal,
        BigDecimal paidToSuppliers,
        BigDecimal openToSuppliers,
        BigDecimal overdueToSuppliers,
        BigDecimal committedToSuppliers,
        BigDecimal receivedFromBooker,
        BigDecimal margin,
        BigDecimal marginPercentage,
        TrafficLight bookerLight,
        TrafficLight suppliersLight,
        TrafficLight coverageLight,
        List<PurchaseSummaryPartDto> parts) {
}
