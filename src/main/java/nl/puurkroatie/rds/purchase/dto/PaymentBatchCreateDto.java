package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Een nieuwe betaalrun: alles wat vrijgegeven is en vervalt tot en met {@code payUntilDate}. Zonder uitvoeringsdatum
 * de eerstvolgende werkdag; zonder rekening de standaardrekening.
 */
public record PaymentBatchCreateDto(
        @NotNull LocalDate payUntilDate,
        LocalDate executionDate,
        UUID organizationBankAccountId) {
}
