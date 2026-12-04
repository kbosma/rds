package nl.puurkroatie.rds.purchase.sepa;

import java.text.Normalizer;
import java.util.Locale;

/** Van een land zoals het in een adres staat ("HR", "Kroatië", "Croatia") naar de ISO-landcode van twee letters. */
public final class Countries {

    private static final Locale[] NAME_LOCALES = {Locale.forLanguageTag("nl"), Locale.ENGLISH, Locale.forLanguageTag("hr")};

    private Countries() {
    }

    /** De ISO-code, of {@code null} als het land niet te herkennen is. */
    public static String isoCode(String country) {
        if (country == null || country.isBlank()) {
            return null;
        }
        String clean = country.strip();
        if (clean.length() == 2) {
            String code = clean.toUpperCase(Locale.ROOT);
            return java.util.Arrays.asList(Locale.getISOCountries()).contains(code) ? code : null;
        }
        String wanted = simplify(clean);
        for (String code : Locale.getISOCountries()) {
            Locale locale = Locale.of("", code);
            for (Locale language : NAME_LOCALES) {
                if (simplify(locale.getDisplayCountry(language)).equals(wanted)) {
                    return code;
                }
            }
        }
        return null;
    }

    private static String simplify(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).strip();
    }
}
