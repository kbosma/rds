package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import nl.puurkroatie.rds.purchase.entity.CostCategory;
import nl.puurkroatie.rds.purchase.entity.PurchaseMethod;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Een nieuwe inkooppost (§4.3).
 *
 * @param bookingId          de boeking; leeg = algemene kosten
 * @param bookingLineId      optioneel: de boekingsregel (accommodatie) waarvoor we inkopen
 * @param bookingActivityId  optioneel: de boekingsactiviteit waarvoor we inkopen (niet samen met een regel)
 * @param supplierId         een bestaande leverancier; of
 * @param newSupplierName    de naam van een nieuwe <em>losse</em> leverancier (§4.4)
 * @param category           de soort; leeg = afgeleid (regel: accommodatie, activiteit: het type, anders algemeen)
 * @param directPayment      verplicht bij direct gekocht: hoe en wanneer betaald (§8)
 */
public record BookingCostCreateDto(
        UUID bookingId,
        UUID bookingLineId,
        UUID bookingActivityId,
        UUID supplierId,
        @Size(max = 255) String newSupplierName,
        @NotBlank @Size(max = 255) String description,
        @NotNull PurchaseMethod purchaseMethod,
        CostCategory category,
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal purchasePrice,
        @Size(max = 100) String supplierReference,
        @Valid DirectPaymentDto directPayment) {
}
