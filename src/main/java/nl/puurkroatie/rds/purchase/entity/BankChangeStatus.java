package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Status van een IBAN-wijziging bij een leverancier (§11.3). Over de API als lowercase-tekst. */
public enum BankChangeStatus {

    PENDING, APPROVED, REJECTED;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static BankChangeStatus fromValue(String value) {
        return EnumValues.parse(BankChangeStatus.class, value);
    }
}
