package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.CostCategory;
import nl.puurkroatie.rds.purchase.entity.PriceStatus;
import nl.puurkroatie.rds.purchase.entity.PurchaseMethod;

import java.math.BigDecimal;
import java.util.UUID;

/** Eén inkooppost in het controle-overzicht, met stoplicht en de reden ervan (§12.1). */
public record PurchaseSummaryCostDto(
        UUID bookingCostId,
        String description,
        String supplierName,
        PurchaseMethod purchaseMethod,
        CostCategory category,
        BigDecimal purchasePrice,
        PriceStatus priceStatus,
        BigDecimal paid,
        BigDecimal open,
        TrafficLight light,
        CostCheck check) {

    /** Waarom een post groen, oranje of rood is. */
    public enum CostCheck {
        /** Geen inkoop: afgehandeld. */
        NOTHING_TO_PAY,
        /** Direct gekocht met bon. */
        RECEIPT_PRESENT,
        /** Direct gekocht zonder bon. */
        RECEIPT_MISSING,
        /** Op rekening, nog niet bevestigd door de leverancier. */
        NOT_CONFIRMED,
        /** Alles betaald. */
        PAID,
        /** Een termijn is over de vervaldatum. */
        OVERDUE,
        /** Nog open, op tijd. */
        OPEN;

        @com.fasterxml.jackson.annotation.JsonValue
        public String toValue() {
            return name().toLowerCase();
        }
    }
}
