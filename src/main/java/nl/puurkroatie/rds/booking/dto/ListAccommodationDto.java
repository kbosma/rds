package nl.puurkroatie.rds.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Een losse accommodatie opnemen in de lijst: een accommodatie in de lijst heeft altijd een code. */
public record ListAccommodationDto(@NotBlank @Size(max = 255) String key) {
}
