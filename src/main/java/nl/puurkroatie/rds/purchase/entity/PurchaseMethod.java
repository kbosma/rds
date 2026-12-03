package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Inkoopwijze van een inkooppost (§3): op rekening, direct gekocht of geen inkoop. Over de API als lowercase-tekst. */
public enum PurchaseMethod {

    ON_ACCOUNT, DIRECT, NONE;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static PurchaseMethod fromValue(String value) {
        return EnumValues.parse(PurchaseMethod.class, value);
    }
}
