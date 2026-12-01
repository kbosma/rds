package nl.puurkroatie.rds.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Een losse accommodatie voor één boeking: naam verplicht, code optioneel (verplicht pas bij opnemen in de lijst),
 * plus adressen met hun soort. Wordt in één keer aangemaakt.
 */
public record UnlistedAccommodationDto(
        @Size(max = 255) String key,
        @NotBlank @Size(max = 255) String name,
        @Valid List<AddressDto> addresses) {
}
