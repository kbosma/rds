package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import nl.puurkroatie.rds.purchase.entity.PaymentAnchor;

import java.math.BigDecimal;

/**
 * Eén regel van het betaalschema van een leverancier (§5.1). De volgorde is de volgorde in de lijst.
 *
 * @param percentage  leeg = "de rest" (alleen de laatste regel)
 * @param offsetDays  dagen na (positief) of vóór (negatief) het anker
 */
public record SupplierPaymentRuleDto(
        @Digits(integer = 3, fraction = 2) BigDecimal percentage,
        @NotNull PaymentAnchor anchor,
        @Min(-730) @Max(730) int offsetDays) {
}
