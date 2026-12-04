package nl.puurkroatie.rds.purchase.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * De controle van één inkooppost op een factuur (§6.5).
 *
 * @param invoicedBefore    al gefactureerd op eerder goedgekeurde facturen
 * @param invoicedNow       gefactureerd op deze factuur
 * @param finalInvoice      of dit de laatste factuur voor de post is (geen deelfactuur): dan wordt vergeleken
 * @param difference        bij een laatste factuur: (eerder + nu) min afgesproken; anders leeg
 * @param toleranceLimit    de grens: de kleinste van € 5 en 2% van het afgesproken bedrag
 * @param aboveTolerance    het verschil is groter dan de grens: een mens beslist
 * @param createdFromInvoice de post is vanuit deze factuur gemaakt: er was geen afspraak om tegen te controleren (§6.6)
 */
public record InvoiceCostCheckDto(
        UUID bookingCostId,
        UUID bookingId,
        String bookingNumber,
        String description,
        BigDecimal agreedPrice,
        BigDecimal invoicedBefore,
        BigDecimal invoicedNow,
        boolean finalInvoice,
        BigDecimal difference,
        BigDecimal toleranceLimit,
        boolean aboveTolerance,
        boolean createdFromInvoice) {
}
