package nl.puurkroatie.rds.purchase.service;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Het zoekveld bij het aanvinken van een factuur (§6.2): één veld voor alles wat op de factuur staat. Elk woord in de
 * zoektekst moet ergens passen:
 * <ul>
 *   <li>een naam, ook deels of anders gespeld ("Janssen" vindt "Jansen"): de boeker en alle reizigers;</li>
 *   <li>een datum ("17-06", "17.6.", "17 juni"): posten op die dag, of een verblijf dat die dag beslaat;</li>
 *   <li>een bedrag ("240", "240,00"): het afgesproken of nog te factureren bedrag, binnen de tolerantie;</li>
 *   <li>een woord ("boot"): omschrijving, accommodatie of activiteit;</li>
 *   <li>een nummer: de referentie van de leverancier of ons boekingsnummer.</li>
 * </ul>
 * Zonder database-extensie: het zoeken gebeurt in de (kleine) lijst open posten van een leverancier.
 */
public final class OpenCostMatcher {

    /** Wat er van één open post doorzocht wordt. */
    public record Candidate(List<String> names, LocalDate from, LocalDate until, List<BigDecimal> amounts,
                            List<String> words, List<String> numbers) {
    }

    private static final Map<String, Integer> MONTHS = Map.ofEntries(
            Map.entry("jan", 1), Map.entry("feb", 2), Map.entry("mrt", 3), Map.entry("maa", 3), Map.entry("mar", 3),
            Map.entry("apr", 4), Map.entry("mei", 5), Map.entry("may", 5), Map.entry("jun", 6), Map.entry("jul", 7),
            Map.entry("aug", 8), Map.entry("sep", 9), Map.entry("okt", 10), Map.entry("oct", 10),
            Map.entry("nov", 11), Map.entry("dec", 12));
    private static final Pattern WRITTEN_DATE = Pattern.compile("\\b(\\d{1,2})\\.?\\s+([a-z]{3})[a-z]*\\.?(?:\\s+(\\d{4}))?\\b");
    private static final Pattern DATE = Pattern.compile("(\\d{1,2})[-./](\\d{1,2})(?:[-./](\\d{2,4}))?\\.?");
    private static final Pattern AMOUNT = Pattern.compile("€?(\\d{1,7})(?:[.,](\\d{1,2}))?");

    private OpenCostMatcher() {
    }

    public static boolean matches(String query, Candidate candidate) {
        List<String> tokens = tokens(query);
        return tokens.stream().allMatch(token -> matchesToken(token, candidate));
    }

    /** De zoektekst in stukjes; "17 juni" wordt één datum "17-6". */
    static List<String> tokens(String query) {
        if (query == null) {
            return List.of();
        }
        String text = normalize(query);
        Matcher written = WRITTEN_DATE.matcher(text);
        StringBuilder rewritten = new StringBuilder();
        while (written.find()) {
            Integer month = MONTHS.get(written.group(2));
            String replacement = month == null ? written.group()
                    : written.group(1) + "-" + month + (written.group(3) != null ? "-" + written.group(3) : "");
            written.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        written.appendTail(rewritten);
        List<String> tokens = new ArrayList<>();
        for (String part : rewritten.toString().split("[\\s;]+")) {
            String token = part.replaceAll("^[,:()\"']+|[,:()\"']+$", "").strip();
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    private static boolean matchesToken(String token, Candidate candidate) {
        Matcher date = DATE.matcher(token);
        if (date.matches() && matchesDate(date, candidate)) {
            return true;
        }
        Matcher amount = AMOUNT.matcher(token);
        if (amount.matches() && matchesAmount(amount, candidate)) {
            return true;
        }
        if (candidate.numbers().stream().filter(n -> n != null).map(OpenCostMatcher::normalize)
                .anyMatch(n -> n.contains(token))) {
            return true;
        }
        if (candidate.words().stream().filter(w -> w != null).map(OpenCostMatcher::normalize)
                .anyMatch(w -> w.contains(token))) {
            return true;
        }
        return token.length() >= 2 && candidate.names().stream().filter(n -> n != null)
                .flatMap(n -> List.of(normalize(n).split("[\\s-]+")).stream())
                .anyMatch(word -> nameMatches(token, word));
    }

    private static boolean matchesDate(Matcher date, Candidate candidate) {
        if (candidate.from() == null) {
            return false;
        }
        int day = Integer.parseInt(date.group(1));
        int month = Integer.parseInt(date.group(2));
        Integer year = date.group(3) == null ? null : Integer.parseInt(date.group(3));
        if (year != null && year < 100) {
            year += 2000;
        }
        LocalDate until = candidate.until() != null ? candidate.until() : candidate.from();
        for (LocalDate d = candidate.from(); !d.isAfter(until); d = d.plusDays(1)) {
            if (d.getDayOfMonth() == day && d.getMonthValue() == month && (year == null || d.getYear() == year)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesAmount(Matcher amount, Candidate candidate) {
        BigDecimal wanted = new BigDecimal(amount.group(1) + (amount.group(2) != null ? "." + amount.group(2) : ""));
        return candidate.amounts().stream().filter(a -> a != null)
                .anyMatch(a -> InvoiceTolerance.within(a, wanted));
    }

    /** Begint met de zoektekst, of lijkt erop: één letter verschil (vanaf 4 letters), twee (vanaf 8). */
    static boolean nameMatches(String token, String word) {
        if (word.startsWith(token)) {
            return true;
        }
        int allowed = token.length() >= 8 ? 2 : token.length() >= 4 ? 1 : 0;
        if (allowed == 0) {
            return false;
        }
        if (distance(token, word) <= allowed) {
            return true;
        }
        // Deels getypt: vergelijk met het begin van de naam van ongeveer dezelfde lengte.
        return word.length() > token.length()
                && distance(token, word.substring(0, token.length())) <= allowed;
    }

    private static int distance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }

    static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace("đ", "d").toLowerCase(Locale.ROOT).strip();
    }
}
