package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Prijsstatus van een inkooppost: geschat of door de leverancier bevestigd. Over de API als lowercase-tekst. */
public enum PriceStatus {

    ESTIMATED, CONFIRMED;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static PriceStatus fromValue(String value) {
        return EnumValues.parse(PriceStatus.class, value);
    }
}
