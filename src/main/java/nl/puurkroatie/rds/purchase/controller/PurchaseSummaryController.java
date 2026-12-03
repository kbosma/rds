package nl.puurkroatie.rds.purchase.controller;

import nl.puurkroatie.rds.purchase.dto.PurchaseSummaryDto;
import nl.puurkroatie.rds.purchase.service.PurchaseSummaryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Het controle-overzicht per boeking (§12.1): verkoop, inkoop, betaald, marge (vóór btw) en stoplichten. */
@RestController
public class PurchaseSummaryController {

    private final PurchaseSummaryService summaryService;

    public PurchaseSummaryController(PurchaseSummaryService summaryService) {
        this.summaryService = summaryService;
    }

    @GetMapping("/api/bookings/{bookingId}/purchase-summary")
    @PreAuthorize("hasAuthority('PURCHASE_READ')")
    public PurchaseSummaryDto forBooking(@PathVariable UUID bookingId) {
        return summaryService.forBooking(bookingId);
    }
}
