package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Status van een inkoopfactuur (§6.3): RECEIVED = ingevoerd (nog te wijzigen), READY = klaar voor goedkeuring, APPROVED = goedgekeurd (termijnen vrijgegeven), REJECTED = afgekeurd. Over de API als lowercase-tekst. */
public enum PurchaseInvoiceStatus {

    RECEIVED, READY, APPROVED, REJECTED;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static PurchaseInvoiceStatus fromValue(String value) {
        return EnumValues.parse(PurchaseInvoiceStatus.class, value);
    }
}
