package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import nl.puurkroatie.rds.purchase.entity.CostCategory;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Een inkooppost wijzigen. Boeking, onderdeel en inkoopwijze liggen vast; die wijzig je door de post te verwijderen en
 * opnieuw te maken. Een nieuwe inkoopprijs komt in het logboek (§10); bij een bevestigde post verandert alleen wat
 * nog open staat.
 */
public record BookingCostUpdateDto(
        UUID supplierId,
        @Size(max = 255) String newSupplierName,
        @NotBlank @Size(max = 255) String description,
        @NotNull CostCategory category,
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal purchasePrice,
        @Size(max = 100) String supplierReference) {
}
