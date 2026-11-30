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

    VEGETARISCH(Category.DIEET),
    VEGANISTISCH(Category.DIEET),
    PESCOTARISCH(Category.DIEET),
    HALAL(Category.DIEET),
    KOOSJER(Category.DIEET),
    GLUTEN(Category.ALLERGIE),
    LACTOSE(Category.ALLERGIE),
    NOTEN(Category.ALLERGIE),
    PINDA(Category.ALLERGIE),
    SCHAALDIEREN(Category.ALLERGIE),
    WEEKDIEREN(Category.ALLERGIE),
    VIS(Category.ALLERGIE),
    EI(Category.ALLERGIE),
    SOJA(Category.ALLERGIE),
    SELDERIJ(Category.ALLERGIE),
    MOSTERD(Category.ALLERGIE),
    SESAM(Category.ALLERGIE),
    SULFIET(Category.ALLERGIE),
    LUPINE(Category.ALLERGIE);

    /** Een dieet is een voorkeur; een allergie of intolerantie kan gevaarlijk zijn en wordt apart getoond. */
    public enum Category { DIEET, ALLERGIE }

    private final Category category;

    DietaryRequirement(Category category) {
        this.category = category;
    }

    public Category getCategory() {
        return category;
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
