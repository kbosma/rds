package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.CostCategory;
import nl.puurkroatie.rds.purchase.entity.PriceStatus;
import nl.puurkroatie.rds.purchase.entity.PurchaseMethod;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Een inkooppost met zijn termijnen, betalingen en logboek van prijswijzigingen. Alleen voor medewerkers met
 * {@code PURCHASE_READ}; komt nooit in de API van het boekerportaal (§11.4).
 *
 * @param paidAmount  betaald aan de leverancier (som van de betalingen op de termijnen)
 * @param openAmount  nog te betalen volgens de termijnen (niet vervallen termijnen min wat betaald is)
 */
public record BookingCostDto(
        UUID bookingCostId,
        UUID bookingId,
        UUID bookingLineId,
        UUID bookingActivityId,
        UUID supplierId,
        String supplierName,
        Boolean supplierListed,
        String description,
        PurchaseMethod purchaseMethod,
        CostCategory category,
        BigDecimal purchasePrice,
        PriceStatus priceStatus,
        String supplierReference,
        LocalDateTime confirmedAt,
        UUID confirmedBy,
        boolean defaultScheduleUsed,
        LocalDateTime coverageAcknowledgedAt,
        UUID coverageAcknowledgedBy,
        /** Ontstaan uit een factuurregel: er was geen afspraak om tegen te controleren (§6.6). */
        boolean createdFromInvoice,
        BigDecimal paidAmount,
        BigDecimal openAmount,
        List<InstallmentDto> installments,
        List<PriceChangeDto> priceChanges,
        LocalDateTime createdAt,
        UUID createdBy,
        LocalDateTime modifiedAt,
        UUID modifiedBy,
        UUID tenantOrganization) {
}
