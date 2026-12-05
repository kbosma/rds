package nl.puurkroatie.rds.purchase.sepa;

import java.util.Set;

/**
 * Landen die meedoen aan SEPA-overboekingen (EPC-lijst), op de landcode waarmee een IBAN begint. Een overboeking naar
 * een IBAN van buiten deze lijst keurt de bank af; zo'n leverancier blijft daarom buiten de betaalrun.
 *
 * <p>Gebieden die het IBAN van hun moederland gebruiken (Åland, de Franse overzeese departementen, Jersey, Guernsey,
 * het eiland Man) vallen vanzelf onder dat land. Een land dat later toetreedt, voeg je hier toe.
 */
public final class SepaCountries {

    private static final Set<String> CODES = Set.of(
            // EU
            "AT", "BE", "BG", "CY", "CZ", "DE", "DK", "EE", "ES", "FI", "FR", "GR", "HR", "HU", "IE", "IT", "LT",
            "LU", "LV", "MT", "NL", "PL", "PT", "RO", "SE", "SI", "SK",
            // EER buiten de EU
            "IS", "LI", "NO",
            // overige deelnemers
            "AD", "CH", "GB", "GI", "MC", "SM", "VA",
            // toegetreden vanaf 2025
            "AL", "MD", "ME", "MK");

    private SepaCountries() {
    }

    /** Of een (opgeschoond) IBAN bij een bank in het SEPA-gebied hoort; {@code null} of te kort is nee. */
    public static boolean isSepaIban(String iban) {
        return iban != null && iban.length() >= 2 && CODES.contains(iban.substring(0, 2));
    }
}
