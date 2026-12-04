package nl.puurkroatie.rds.purchase.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Een open inkooppost om aan te vinken bij het invoeren van een factuur (§6.2): herkenbaar aan datum, boeking, namen,
 * omschrijving en bedrag.
 *
 * @param alreadyInvoiced op andere (niet-afgekeurde) facturen gefactureerd
 * @param toInvoice       afgesproken min al gefactureerd: het voorgestelde bedrag bij aanvinken
 */
public record OpenCostDto(
        UUID bookingCostId,
        UUID bookingId,
        String bookingNumber,
        LocalDate fromDate,
        LocalDate untilDate,
        List<String> names,
        int travelerCount,
        String description,
        String supplierReference,
        UUID supplierId,
        String supplierName,
        BigDecimal agreedPrice,
        BigDecimal alreadyInvoiced,
        BigDecimal toInvoice,
        boolean confirmed) {
}
