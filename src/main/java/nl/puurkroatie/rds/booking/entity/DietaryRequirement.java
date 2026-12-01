package nl.puurkroatie.rds.booking.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/**
 * Een dieet of een allergie/intolerantie van een reiziger, uit een vaste lijst. De allergieën zijn de 14 allergenen
 * die horeca in de EU moet kunnen melden, plus lactose. Wat er niet in staat, gaat in de vrije toelichting van de
 * reiziger. De waarden staan ook in de CHECK-constraint van {@code traveler_dietary_requirement} (V29).
 */
public enum DietaryRequirement {

    VEGETARISCH(Category.DIEET, "vegetarisch"),
    VEGANISTISCH(Category.DIEET, "veganistisch"),
    PESCOTARISCH(Category.DIEET, "pescotarisch"),
    HALAL(Category.DIEET, "halal"),
    KOOSJER(Category.DIEET, "koosjer"),
    GLUTEN(Category.ALLERGIE, "gluten"),
    LACTOSE(Category.ALLERGIE, "lactose"),
    NOTEN(Category.ALLERGIE, "noten"),
    PINDA(Category.ALLERGIE, "pinda's"),
    SCHAALDIEREN(Category.ALLERGIE, "schaaldieren"),
    WEEKDIEREN(Category.ALLERGIE, "weekdieren"),
    VIS(Category.ALLERGIE, "vis"),
    EI(Category.ALLERGIE, "ei"),
    SOJA(Category.ALLERGIE, "soja"),
    SELDERIJ(Category.ALLERGIE, "selderij"),
    MOSTERD(Category.ALLERGIE, "mosterd"),
    SESAM(Category.ALLERGIE, "sesam"),
    SULFIET(Category.ALLERGIE, "sulfiet"),
    LUPINE(Category.ALLERGIE, "lupine");

    /** Een dieet is een voorkeur; een allergie of intolerantie kan gevaarlijk zijn en wordt apart getoond. */
    public enum Category { DIEET, ALLERGIE }

    private final Category category;
    /** Label in documenten en e-mails (templates zijn Nederlandstalig), bv. "pinda's". */
    private final String label;

    DietaryRequirement(Category category, String label) {
        this.category = category;
        this.label = label;
    }

    public Category getCategory() {
        return category;
    }

    public String getLabel() {
        return label;
    }

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static DietaryRequirement fromValue(String value) {
        return EnumValues.parse(DietaryRequirement.class, value);
    }
}
