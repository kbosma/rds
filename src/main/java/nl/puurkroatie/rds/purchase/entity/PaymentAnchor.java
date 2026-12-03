package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Vanaf welke datum een regel van het betaalschema rekent (§5.1). Over de API als lowercase-tekst. */
public enum PaymentAnchor {

    CONFIRMATION, ARRIVAL, DEPARTURE, END_OF_MONTH, INVOICE_DATE;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static PaymentAnchor fromValue(String value) {
        return EnumValues.parse(PaymentAnchor.class, value);
    }
}
