package nl.puurkroatie.rds.purchase.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import nl.puurkroatie.rds.common.EnumValues;

/**
 * Hoe een regel van het bankafschrift gekoppeld is (§9). AUTOMATIC = via het betaalkenmerk; PAYMENT = door een
 * medewerker aan een overboeking uit een betaalrun; INSTALLMENTS = door een medewerker aan termijnen (er is daarvoor een
 * betaling gemaakt); REVERSAL = terugboeking van een overboeking. Over de API als lowercase-tekst.
 */
public enum BankTransactionMatch {

    AUTOMATIC, PAYMENT, INSTALLMENTS, REVERSAL;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static BankTransactionMatch fromValue(String value) {
        return EnumValues.parse(BankTransactionMatch.class, value);
    }
}
