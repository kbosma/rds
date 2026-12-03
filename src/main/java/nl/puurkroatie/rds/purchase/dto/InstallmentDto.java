package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.InstallmentKind;
import nl.puurkroatie.rds.purchase.entity.InstallmentStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Een termijn met wat erop betaald is. {@code status} en {@code overdue} zijn afgeleid (§5.4).
 *
 * @param overdue  over de vervaldatum en nog niet (helemaal) betaald; nooit bij "wacht op factuur"
 */
public record InstallmentDto(
        UUID bookingCostInstallmentId,
        int sequence,
        InstallmentKind kind,
        BigDecimal amount,
        LocalDate dueDate,
        boolean awaitingInvoice,
        Integer invoiceOffsetDays,
        LocalDateTime releasedAt,
        UUID releasedBy,
        boolean cancelled,
        BigDecimal paidAmount,
        InstallmentStatus status,
        boolean overdue,
        List<PaymentAllocationDto> payments) {
}
