package nl.puurkroatie.rds.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Een losse leverancier opnemen in de lijst: een leverancier in de lijst heeft altijd een code. */
public record ListSupplierDto(@NotBlank @Size(max = 255) String key) {
}
