package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Status van een betaalrun (§7.4). Over de API als lowercase-tekst. */
public enum PaymentBatchStatus {

    DRAFT, APPROVED, FILE_CREATED, COMPLETED, CANCELLED;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static PaymentBatchStatus fromValue(String value) {
        return EnumValues.parse(PaymentBatchStatus.class, value);
    }
}
