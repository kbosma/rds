package nl.puurkroatie.rds.purchase.sepa;

import java.text.Normalizer;

/**
 * Tekst voor het betaalbestand: het Europese betaalverkeer accepteert alleen a-z, A-Z, 0-9 en / - ? : ( ) . , ' + en
 * spatie. Bijzondere tekens worden omgezet (č/ć → c, š → s, ž → z, đ → d, enzovoort, §7.5); wat niet om te zetten is,
 * wordt een spatie. In RDS zelf blijft de naam ongewijzigd.
 */
public final class SepaText {

    private SepaText() {
    }

    public static String clean(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String replaced = value
                .replace("đ", "d").replace("Đ", "D")
                .replace("ß", "ss").replace("æ", "ae").replace("Æ", "AE")
                .replace("ø", "o").replace("Ø", "O").replace("ł", "l").replace("Ł", "L")
                .replace("&", "+");
        String ascii = Normalizer.normalize(replaced, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String allowed = ascii.replaceAll("[^A-Za-z0-9/\\-?:().,'+ ]", " ").replaceAll("\\s+", " ").strip();
        return allowed.length() <= maxLength ? allowed : allowed.substring(0, maxLength).strip();
    }
}
