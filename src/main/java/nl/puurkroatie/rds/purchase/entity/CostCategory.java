package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Soort: waar een bedrag voor is (§13.3). Vaste lijst, geen instelling. Over de API als lowercase-tekst. */
public enum CostCategory {

    ACCOMMODATIE, TOUR, EXCURSIE, TICKET, TRANSFER, TOERISTENBELASTING, ALGEMEEN;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static CostCategory fromValue(String value) {
        return EnumValues.parse(CostCategory.class, value);
    }
}
