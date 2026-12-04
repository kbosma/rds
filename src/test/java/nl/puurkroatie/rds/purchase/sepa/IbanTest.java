package nl.puurkroatie.rds.purchase.sepa;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IbanTest {

    @Test
    void validIbans() {
        assertTrue(Iban.isValid("NL91ABNA0417164300"));
        assertTrue(Iban.isValid("HR1210010051863000160"));
        assertTrue(Iban.isValid("DE89370400440532013000"));
        assertEquals("NL91ABNA0417164300", Iban.require("nl91 abna 0417 1643 00"));
    }

    @Test
    void invalidIbans() {
        assertFalse(Iban.isValid("NL00ABNA0417164300"), "Verkeerd controlegetal");
        assertFalse(Iban.isValid("NL91"));
        assertFalse(Iban.isValid(null));
        assertThrows(IllegalArgumentException.class, () -> Iban.require("1234"));
    }

    @Test
    void bic() {
        assertEquals("ZABAHR2X", Iban.optionalBic("zaba hr2x"));
        assertEquals("COBADEFFXXX", Iban.optionalBic("COBADEFFXXX"));
        assertNull(Iban.optionalBic(" "));
        assertThrows(IllegalArgumentException.class, () -> Iban.optionalBic("ABC"));
    }
}
