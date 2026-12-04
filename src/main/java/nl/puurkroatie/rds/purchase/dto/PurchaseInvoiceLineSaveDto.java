package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Een factuurregel: aangevinkt bij een bestaande inkooppost ({@code bookingCostId}), een nieuwe inkooppost vanuit de
 * regel ({@code newCost}, §6.6), of (nog) niet gekoppeld (allebei leeg).
 *
 * @param partial een deelfactuur (bijvoorbeeld het voorschot): niet tegen de afgesproken prijs controleren
 */
public record PurchaseInvoiceLineSaveDto(
        UUID bookingCostId,
        @Valid InvoiceNewCostDto newCost,
        @Size(max = 255) String description,
        @NotNull BigDecimal amount,
        Boolean partial) {

    public boolean isPartial() {
        return Boolean.TRUE.equals(partial);
    }
}
