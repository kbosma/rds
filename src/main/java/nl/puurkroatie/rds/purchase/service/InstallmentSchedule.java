package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.entity.InstallmentKind;
import nl.puurkroatie.rds.purchase.entity.PaymentAnchor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Rekent de termijnen van een inkooppost uit het betaalschema van de leverancier (docs/voorstel-leveranciersbetalingen.md,
 * §5). Zonder eigen code van de organisatie: alleen vaste spelregels.
 *
 * <ul>
 *   <li>Zonder eigen schema geldt de vaste regel: 100%, 30 dagen na factuurdatum (§5.2).</li>
 *   <li>Het laatste termijn is altijd de rest: inkoopprijs min de eerdere termijnen.</li>
 *   <li>Anker <em>factuurdatum</em>: eerst een verwachte datum (de vertrekdatum) en "wacht op factuur" (§5.1).</li>
 *   <li>Ligt een vervaldatum in het verleden, dan vervalt hij vandaag. Een eerder termijn vervalt nooit na een later
 *       termijn. Termijnen op dezelfde dag worden samengevoegd (late boeking: gewoon 100% nu).</li>
 *   <li>Eén termijn heet {@code FULL}; anders voorschotten en een restant.</li>
 * </ul>
 */
public final class InstallmentSchedule {

    /** De vaste regel voor een leverancier zonder eigen schema (§5.2). */
    public static final List<Rule> DEFAULT_RULES = List.of(new Rule(null, PaymentAnchor.INVOICE_DATE, 30));

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** Eén regel van het schema; {@code percentage == null} is "de rest". */
    public record Rule(BigDecimal percentage, PaymentAnchor anchor, int offsetDays) {
        public Rule {
            Objects.requireNonNull(anchor, "anchor");
        }
    }

    /**
     * De datums waar de regels vanaf rekenen. Aankomst en vertrek mogen leeg zijn; dan geldt de bevestigingsdatum.
     */
    public record AnchorDates(LocalDate confirmation, LocalDate arrival, LocalDate departure) {
        public AnchorDates {
            Objects.requireNonNull(confirmation, "confirmation");
        }

        LocalDate arrivalOrConfirmation() {
            return arrival != null ? arrival : confirmation;
        }

        LocalDate departureOrConfirmation() {
            return departure != null ? departure : arrivalOrConfirmation();
        }
    }

    /** Een berekend termijn. */
    public record Planned(InstallmentKind kind, BigDecimal amount, LocalDate dueDate, boolean awaitingInvoice,
                          Integer invoiceOffsetDays) {
    }

    private InstallmentSchedule() {
    }

    /**
     * @param price  de inkoopprijs (niet negatief); bij € 0 zijn er geen termijnen
     * @param rules  het schema van de leverancier; leeg = de vaste regel
     * @param dates  de ankerdatums
     * @param today  vandaag (vervaldatums in het verleden worden vandaag)
     */
    public static List<Planned> calculate(BigDecimal price, List<Rule> rules, AnchorDates dates, LocalDate today) {
        Objects.requireNonNull(price, "price");
        if (price.signum() < 0) {
            throw new IllegalArgumentException("Purchase price must not be negative");
        }
        if (price.signum() == 0) {
            return List.of();
        }
        List<Rule> effective = rules == null || rules.isEmpty() ? DEFAULT_RULES : rules;

        List<Planned> raw = new ArrayList<>();
        BigDecimal allocated = BigDecimal.ZERO;
        for (int i = 0; i < effective.size(); i++) {
            Rule rule = effective.get(i);
            boolean last = i == effective.size() - 1;
            BigDecimal amount = last
                    ? price.subtract(allocated)
                    : price.multiply(rule.percentage()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            allocated = allocated.add(amount);
            boolean awaitingInvoice = rule.anchor() == PaymentAnchor.INVOICE_DATE;
            LocalDate due = dueDate(rule, dates);
            if (due.isBefore(today)) {
                due = today;
            }
            raw.add(new Planned(null, amount, due, awaitingInvoice, awaitingInvoice ? rule.offsetDays() : null));
        }

        // Een eerder termijn vervalt nooit na een later termijn (late boeking: het restant vervalt al vandaag).
        for (int i = raw.size() - 2; i >= 0; i--) {
            Planned p = raw.get(i);
            LocalDate next = raw.get(i + 1).dueDate();
            if (p.dueDate().isAfter(next)) {
                raw.set(i, new Planned(null, p.amount(), next, p.awaitingInvoice(), p.invoiceOffsetDays()));
            }
        }

        List<Planned> merged = new ArrayList<>();
        for (Planned p : raw) {
            Planned previous = merged.isEmpty() ? null : merged.get(merged.size() - 1);
            if (previous != null && previous.dueDate().equals(p.dueDate()) && previous.awaitingInvoice() == p.awaitingInvoice()) {
                merged.set(merged.size() - 1, new Planned(null, previous.amount().add(p.amount()), p.dueDate(),
                        p.awaitingInvoice(), previous.invoiceOffsetDays()));
            } else {
                merged.add(p);
            }
        }
        merged.removeIf(p -> p.amount().signum() == 0);

        List<Planned> result = new ArrayList<>();
        for (int i = 0; i < merged.size(); i++) {
            Planned p = merged.get(i);
            InstallmentKind kind = merged.size() == 1 ? InstallmentKind.FULL
                    : i == merged.size() - 1 ? InstallmentKind.BALANCE : InstallmentKind.DEPOSIT;
            result.add(new Planned(kind, p.amount(), p.dueDate(), p.awaitingInvoice(), p.invoiceOffsetDays()));
        }
        return result;
    }

    /**
     * Controleert een schema: percentages tussen 0 en 100, alleen de laatste regel mag "de rest" zijn, en de
     * percentages samen niet meer dan 100% (of precies 100% als de laatste regel geen rest is).
     *
     * @throws IllegalArgumentException met een uitleg in gewone woorden
     */
    public static void validate(List<Rule> rules) {
        if (rules == null || rules.isEmpty()) {
            return;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (int i = 0; i < rules.size(); i++) {
            Rule rule = rules.get(i);
            boolean last = i == rules.size() - 1;
            if (rule.percentage() == null) {
                if (!last) {
                    throw new IllegalArgumentException("Alleen de laatste regel van het betaalschema mag \"de rest\" zijn");
                }
                continue;
            }
            if (rule.percentage().signum() <= 0 || rule.percentage().compareTo(HUNDRED) > 0) {
                throw new IllegalArgumentException("Een percentage in het betaalschema ligt tussen 0 en 100");
            }
            sum = sum.add(rule.percentage());
        }
        boolean lastIsRest = rules.get(rules.size() - 1).percentage() == null;
        if (lastIsRest ? sum.compareTo(HUNDRED) >= 0 : sum.compareTo(HUNDRED) != 0) {
            throw new IllegalArgumentException(lastIsRest
                    ? "De percentages vóór \"de rest\" zijn samen minder dan 100%"
                    : "De percentages van het betaalschema zijn samen precies 100%, of de laatste regel is \"de rest\"");
        }
    }

    private static LocalDate dueDate(Rule rule, AnchorDates dates) {
        LocalDate anchor = switch (rule.anchor()) {
            case CONFIRMATION -> dates.confirmation();
            case ARRIVAL -> dates.arrivalOrConfirmation();
            case DEPARTURE -> dates.departureOrConfirmation();
            case END_OF_MONTH -> dates.arrivalOrConfirmation().with(TemporalAdjusters.lastDayOfMonth());
            // Verwachte datum tot de factuur er is (§5.1); de echte datum is factuurdatum + offset.
            case INVOICE_DATE -> dates.departureOrConfirmation();
        };
        return rule.anchor() == PaymentAnchor.INVOICE_DATE ? anchor : anchor.plusDays(rule.offsetDays());
    }
}
