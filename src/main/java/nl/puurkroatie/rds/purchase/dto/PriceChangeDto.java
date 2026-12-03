package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.PriceChangeReason;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Eén regel uit het logboek van prijswijzigingen (§10). {@code createdBy} is leeg bij een automatische wijziging. */
public record PriceChangeDto(
        UUID bookingCostPriceChangeId,
        BigDecimal oldPrice,
        BigDecimal newPrice,
        PriceChangeReason reason,
        boolean automatic,
        LocalDateTime createdAt,
        UUID createdBy) {
}
