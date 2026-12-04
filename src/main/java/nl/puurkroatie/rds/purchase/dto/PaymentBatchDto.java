package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.PaymentBatchStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Een betaalrun met één overboeking per leverancier (§7.1).
 *
 * @param skipped            leveranciers met iets te betalen die niet in de run zitten, en waarom (alleen bij een concept)
 * @param secondPersonNeeded er zijn meerdere goedkeurders: een ander dan de maker keurt goed (§11.2)
 */
public record PaymentBatchDto(
        UUID paymentBatchId,
        LocalDate payUntilDate,
        LocalDate executionDate,
        UUID organizationBankAccountId,
        String bankAccountIban,
        String bankAccountHolder,
        PaymentBatchStatus status,
        BigDecimal totalAmount,
        List<PaymentBatchPaymentDto> payments,
        List<PaymentBatchSkippedDto> skipped,
        boolean secondPersonNeeded,
        LocalDateTime createdAt,
        UUID createdBy,
        LocalDateTime approvedAt,
        UUID approvedBy,
        LocalDateTime fileCreatedAt,
        UUID fileCreatedBy) {
}
