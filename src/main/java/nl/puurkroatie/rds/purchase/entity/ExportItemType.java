package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonValue;

/** Wat er in een export naar de boekhouding kan zitten (§13.4). Over de API als lowercase-tekst. */
public enum ExportItemType {

    PURCHASE_INVOICE, SUPPLIER_PAYMENT, BOOKING, BOOKER_PAYMENT, PRICE_CHANGE;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }
}
