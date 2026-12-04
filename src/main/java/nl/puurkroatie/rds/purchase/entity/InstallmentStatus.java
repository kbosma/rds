package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Afgeleide status van een termijn (§5.4); wordt niet opgeslagen. Over de API als lowercase-tekst. */
public enum InstallmentStatus {

    OPEN, AWAITING_INVOICE, RELEASED, IN_PAYMENT_RUN, PARTIALLY_PAID, PAID, CANCELLED;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static InstallmentStatus fromValue(String value) {
        return EnumValues.parse(InstallmentStatus.class, value);
    }
}
