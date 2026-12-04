package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Een overboeking op betaald of mislukt zetten (tot het afletteren in fase 3). */
public record PaymentMarkDto(LocalDate paymentDate, @Size(max = 255) String note) {
}
