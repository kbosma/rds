package nl.puurkroatie.rds.purchase.sepa;

import java.math.BigInteger;
import java.util.Locale;
import java.util.regex.Pattern;

/** IBAN en BIC: opschonen en controleren (ISO 13616, modulo 97; ISO 9362). */
public final class Iban {

    private static final Pattern IBAN = Pattern.compile("[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}");
    private static final Pattern BIC = Pattern.compile("[A-Z]{4}[A-Z]{2}[A-Z0-9]{2}([A-Z0-9]{3})?");
    private static final BigInteger NINETY_SEVEN = BigInteger.valueOf(97);

    private Iban() {
    }

    /** Zonder spaties, in hoofdletters; {@code null} of leeg blijft {@code null}. */
    public static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String clean = value.replaceAll("[\\s.-]", "").toUpperCase(Locale.ROOT);
        return clean.isEmpty() ? null : clean;
    }

    public static boolean isValid(String iban) {
        if (iban == null || !IBAN.matcher(iban).matches()) {
            return false;
        }
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        StringBuilder digits = new StringBuilder();
        for (char c : rearranged.toCharArray()) {
            digits.append(Character.isLetter(c) ? String.valueOf(c - 'A' + 10) : String.valueOf(c));
        }
        return new BigInteger(digits.toString()).mod(NINETY_SEVEN).intValue() == 1;
    }

    /** Een geldig, opgeschoond IBAN; anders een {@link IllegalArgumentException}. */
    public static String require(String value) {
        String iban = normalize(value);
        if (!isValid(iban)) {
            throw new IllegalArgumentException("Dit is geen geldig IBAN: " + value);
        }
        return iban;
    }

    /** Een opgeschoonde BIC, of {@code null} als er geen is; een ongeldige BIC geeft een {@link IllegalArgumentException}. */
    public static String optionalBic(String value) {
        String bic = normalize(value);
        if (bic != null && !BIC.matcher(bic).matches()) {
            throw new IllegalArgumentException("Dit is geen geldige BIC: " + value);
        }
        return bic;
    }
}
