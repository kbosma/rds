package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Hoe een factuurregel aan een inkooppost is gekoppeld: aangevinkt (§6.2), automatisch (e-factuur, fase 4, §6.7) of een nieuwe inkooppost vanuit de regel (§6.6). Over de API als lowercase-tekst. */
public enum InvoiceLineMatch {

    SELECTED, AUTOMATIC, NEW_COST;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static InvoiceLineMatch fromValue(String value) {
        return EnumValues.parse(InvoiceLineMatch.class, value);
    }
}
