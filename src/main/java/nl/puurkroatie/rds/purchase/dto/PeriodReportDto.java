package nl.puurkroatie.rds.purchase.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Overzicht per periode (§12.3): verkocht, ontvangen, ingekocht, betaald en de marge (vóór btw) van de reizen met
 * vertrek in de periode, in totaal en per reis.
 */
public record PeriodReportDto(LocalDate from, LocalDate until, Figures total, List<Trip> trips) {

    public record Figures(int bookingCount, BigDecimal sold, BigDecimal received, BigDecimal purchased, BigDecimal paid,
                          BigDecimal margin, BigDecimal marginPercentage) {
    }

    public record Trip(UUID bookingId, String bookingNumber, String bookerName, LocalDate departure,
                       LocalDate returnDate, BigDecimal sold, BigDecimal received, BigDecimal purchased, BigDecimal paid,
                       BigDecimal margin, BigDecimal marginPercentage) {
    }
}
