package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Een termijn handmatig (deels) op betaald zetten (fase 1, §9): bedrag, datum en hoe. Het bewijs komt er apart bij.
 *
 * @param paymentMethod  leeg = overboeking
 */
public record PaymentRegistrationDto(
        @NotNull @Digits(integer = 10, fraction = 2) BigDecimal amount,
        @NotNull LocalDate paymentDate,
        SupplierPaymentMethod paymentMethod,
        @Size(max = 255) String note) {
}
