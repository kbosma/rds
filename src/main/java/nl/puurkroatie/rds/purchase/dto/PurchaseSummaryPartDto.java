package nl.puurkroatie.rds.purchase.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Eén onderdeel in het controle-overzicht: een boekingsregel, een activiteit, of de boeking als geheel (posten zonder
 * onderdeel). {@code light} is leeg als er voor het onderdeel nog geen inkoop is vastgelegd.
 */
public record PurchaseSummaryPartDto(
        PartType type,
        UUID partId,
        String label,
        LocalDate fromDate,
        LocalDate untilDate,
        BigDecimal salesPrice,
        BigDecimal purchasePrice,
        BigDecimal paid,
        BigDecimal open,
        BigDecimal margin,
        TrafficLight light,
        List<PurchaseSummaryCostDto> costs) {

    public enum PartType {
        LINE, ACTIVITY, BOOKING;

        @com.fasterxml.jackson.annotation.JsonValue
        public String toValue() {
            return name().toLowerCase();
        }
    }
}
