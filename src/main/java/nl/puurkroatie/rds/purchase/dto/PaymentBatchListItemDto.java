package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.PaymentBatchStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Een betaalrun in de lijst. */
public record PaymentBatchListItemDto(
        UUID paymentBatchId,
        LocalDate payUntilDate,
        LocalDate executionDate,
        String bankAccountIban,
        PaymentBatchStatus status,
        int paymentCount,
        BigDecimal totalAmount,
        LocalDateTime createdAt,
        UUID createdBy,
        LocalDateTime approvedAt,
        UUID approvedBy) {
}
