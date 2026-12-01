package nl.puurkroatie.rds.booking.service;

import nl.puurkroatie.rds.booking.entity.DietaryRequirement;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/**
 * Invoer van dieetwensen omzetten naar wat we opslaan; gedeeld door de medewerkers-API en het boekerportaal, zodat
 * beide dezelfde regels hanteren.
 */
public final class DietaryInput {

    private DietaryInput() {
    }

    /** Tekstwaarden naar de vaste lijst; leeg of ontbrekend = geen. Een onbekende waarde geeft een 400 (via EnumValues). */
    public static Set<DietaryRequirement> requirements(Collection<String> values) {
        Set<DietaryRequirement> result = EnumSet.noneOf(DietaryRequirement.class);
        if (values != null) {
            values.forEach(value -> result.add(DietaryRequirement.fromValue(value)));
        }
        return result;
    }

    /** Lege toelichting = geen toelichting; spaties eromheen weg. */
    public static String notes(String notes) {
        return notes == null || notes.isBlank() ? null : notes.strip();
    }
}
