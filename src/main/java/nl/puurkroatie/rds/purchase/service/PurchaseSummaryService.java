package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.PurchaseSummaryDto;

import java.util.UUID;

/** Het controle-overzicht per boeking (§12.1). */
public interface PurchaseSummaryService {

    PurchaseSummaryDto forBooking(UUID bookingId);
}
