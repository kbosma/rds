package nl.puurkroatie.rds.purchase.sepa;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SepaCountriesTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "HR1210010051863000160",       // Kroatië (eurozone)
            "NL91ABNA0417164300",          // Nederland
            "PL61109010140000071219812874", // Polen (EU, geen euro)
            "NO9386011117947",             // Noorwegen (EER)
            "CH9300762011623852957",       // Zwitserland
            "GB29NWBK60161331926819",      // Verenigd Koninkrijk
            "ME25505000012345678951",      // Montenegro (vanaf 2025)
    })
    void sepaIbans(String iban) {
        assertTrue(SepaCountries.isSepaIban(iban), iban);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "TR330006100519786457841326",  // Turkije
            "BA391290079401028494",        // Bosnië en Herzegovina
            "RS35260005601001611379",      // Servië
            "AE070331234567890123456",     // Verenigde Arabische Emiraten
            "X",
    })
    void otherIbans(String iban) {
        assertFalse(SepaCountries.isSepaIban(iban), iban);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void nothing_isNotSepa(String iban) {
        assertFalse(SepaCountries.isSepaIban(iban));
    }
}
