package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.InstallmentKind;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Een termijn in een overboeking.
 *
 * @param coverageRed de boeking komt hiermee op rood in de dekking: we betalen meer dan de boeker betaalde (§12.4)
 */
public record PaymentBatchItemDto(
        UUID bookingCostInstallmentId,
        UUID bookingCostId,
        UUID bookingId,
        String bookingNumber,
        String description,
        String supplierReference,
        InstallmentKind kind,
        LocalDate dueDate,
        BigDecimal amount,
        boolean coverageRed) {
}
