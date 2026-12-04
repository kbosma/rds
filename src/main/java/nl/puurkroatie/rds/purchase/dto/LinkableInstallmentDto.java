package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.InstallmentKind;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Een termijn van een leverancier waaraan een afschrijving gekoppeld kan worden: nog iets te betalen, niet in een betaalrun. */
public record LinkableInstallmentDto(
        UUID bookingCostInstallmentId,
        UUID bookingCostId,
        UUID bookingId,
        String bookingNumber,
        String description,
        String supplierReference,
        InstallmentKind kind,
        LocalDate dueDate,
        BigDecimal amount,
        BigDecimal payable,
        boolean released) {
}
