package nl.puurkroatie.rds.bookerportal.dto;

import java.util.List;
import java.util.UUID;

/** Een reiziger van de eigen boeking met zijn dieetwensen, zoals de boeker die in het portaal ziet en wijzigt. */
public record PortalTravelerDietaryDto(
        UUID travelerId,
        String firstname,
        String prefix,
        String lastname,
        List<String> dietaryRequirements,
        String dietaryNotes) {
}
