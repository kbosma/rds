package nl.puurkroatie.rds.purchase.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Overzicht per leverancier (§12.2) over de reizen met vertrek in de periode (en kosten zonder boeking die in de periode
 * zijn vastgelegd).
 */
public record SupplierReportDto(LocalDate from, LocalDate until, List<Row> rows, Row total) {

    /**
     * @param agreed              afgesproken inkoopprijs
     * @param invoiced            op goedgekeurde facturen
     * @param open                nog te betalen (negatief bij een tegoed)
     * @param overdue             waarvan over de vervaldatum
     * @param invoiceAdjustments  hoe vaak de prijs is aangepast op een factuur (§6.5)
     * @param invoiceAdjustmentAmount de som van die aanpassingen
     */
    public record Row(UUID supplierId, String supplierName, int costCount, BigDecimal agreed, BigDecimal invoiced,
                      BigDecimal paid, BigDecimal open, BigDecimal overdue, int invoiceAdjustments,
                      BigDecimal invoiceAdjustmentAmount) {
    }
}
