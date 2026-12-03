package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentMethod;

import java.time.LocalDate;

/** Hoe en wanneer een directe aankoop is betaald (§8). De bon komt er apart bij. */
public record DirectPaymentDto(
        @NotNull SupplierPaymentMethod paymentMethod,
        @NotNull LocalDate paymentDate,
        @Size(max = 255) String note) {
}
