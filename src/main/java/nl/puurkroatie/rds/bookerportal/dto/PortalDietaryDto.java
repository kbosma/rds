package nl.puurkroatie.rds.bookerportal.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * De dieetwensen van alle reizigers van de eigen boeking, en tot wanneer de boeker ze mag wijzigen.
 *
 * @param lastChangeDate laatste dag waarop wijzigen kan (inclusief); leeg als de boeking nog geen vertrekdatum heeft
 * @param changeable     of wijzigen vandaag (nog) kan
 */
public record PortalDietaryDto(
        LocalDate lastChangeDate,
        boolean changeable,
        List<PortalTravelerDietaryDto> travelers) {
}
