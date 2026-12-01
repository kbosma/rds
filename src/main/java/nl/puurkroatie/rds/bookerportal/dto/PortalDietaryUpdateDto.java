package nl.puurkroatie.rds.bookerportal.dto;

import jakarta.validation.constraints.Size;

import java.util.List;

/** Nieuwe dieetwensen van één reiziger: keuzes uit de vaste lijst (tekstwaarden) en een vrije toelichting. */
public record PortalDietaryUpdateDto(
        List<String> dietaryRequirements,
        @Size(max = 500) String dietaryNotes) {
}
