package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Reden van een prijswijziging in het logboek (§10). Over de API als lowercase-tekst. */
public enum PriceChangeReason {

    INVOICE, PAID_AMOUNT, MANUAL;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static PriceChangeReason fromValue(String value) {
        return EnumValues.parse(PriceChangeReason.class, value);
    }
}
