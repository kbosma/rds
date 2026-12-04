package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.Size;
import nl.puurkroatie.rds.purchase.entity.CostCategory;

import java.util.UUID;

/**
 * Een nieuwe inkooppost vanuit een factuurregel (§6.6): bij een boeking (eventueel een regel of activiteit), of zonder
 * boeking voor algemene kosten. De leverancier is die van de factuur, de inkoopprijs het bedrag van de regel.
 */
public record InvoiceNewCostDto(
        UUID bookingId,
        UUID bookingLineId,
        UUID bookingActivityId,
        CostCategory category,
        @Size(max = 255) String description) {
}
