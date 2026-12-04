package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/** Status van een betaling aan een leverancier. PREPARED = in een betaalrun, SENT = in het betaalbestand, PAID = betaald, FAILED = mislukt of de betaalrun is geannuleerd (§7.4). Over de API als lowercase-tekst. */
public enum SupplierPaymentStatus {

    PREPARED, SENT, PAID, FAILED;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static SupplierPaymentStatus fromValue(String value) {
        return EnumValues.parse(SupplierPaymentStatus.class, value);
    }
}
