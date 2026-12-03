package nl.puurkroatie.rds.purchase.dto;

import java.math.BigDecimal;

/**
 * De dekking bij het bevestigen van een inkooppost (§12.4): heeft de boeker minder betaald dan de leveranciers na deze
 * bevestiging zouden krijgen? Altijd een gewone waarschuwing, nooit een blokkade.
 *
 * @param receivedFromBooker   ontvangen van de boeker (Mollie, betaald)
 * @param paidToSuppliers      al betaald aan leveranciers voor deze boeking
 * @param committedToSuppliers bevestigd maar nog niet betaald
 * @param thisCost             de inkoopprijs van de post die je bevestigt
 * @param warning              ontvangen &lt; betaald + bevestigd + deze post
 */
public record CoverageCheckDto(
        BigDecimal receivedFromBooker,
        BigDecimal paidToSuppliers,
        BigDecimal committedToSuppliers,
        BigDecimal thisCost,
        boolean warning) {
}
