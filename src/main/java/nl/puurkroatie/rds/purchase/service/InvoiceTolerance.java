package nl.puurkroatie.rds.purchase.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * De tolerantie bij een verschil tussen factuur en afspraak (§6.5): de kleinste van € 5 en 2% van het afgesproken
 * bedrag, in beide richtingen. Vast; geen instelling.
 */
public final class InvoiceTolerance {

    private static final BigDecimal FIXED = new BigDecimal("5.00");
    private static final BigDecimal PERCENTAGE = new BigDecimal("0.02");

    private InvoiceTolerance() {
    }

    public static BigDecimal limit(BigDecimal agreed) {
        return agreed.abs().multiply(PERCENTAGE).setScale(2, RoundingMode.HALF_UP).min(FIXED);
    }

    public static boolean within(BigDecimal agreed, BigDecimal invoiced) {
        return invoiced.subtract(agreed).abs().compareTo(limit(agreed)) <= 0;
    }
}
