package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Soort termijn: voorschot, restant, alles in één keer, annuleringskosten of tegoed (negatief). Over de API als lowercase-tekst. */
public enum InstallmentKind {

    DEPOSIT, BALANCE, FULL, CANCELLATION_FEE, CREDIT;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static InstallmentKind fromValue(String value) {
        return EnumValues.parse(InstallmentKind.class, value);
    }
}
