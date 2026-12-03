package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Hoe een leverancier is betaald (§8). Over de API als lowercase-tekst. */
public enum SupplierPaymentMethod {

    TRANSFER, CREDIT_CARD, IDEAL, PIN, CASH, ADVANCED;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static SupplierPaymentMethod fromValue(String value) {
        return EnumValues.parse(SupplierPaymentMethod.class, value);
    }
}
