package nl.puurkroatie.rds.purchase.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Wat er in een export voor deze periode zou komen, per soort onderdeel: nieuw en correctie (gewijzigd na een eerdere
 * export). Plus de voorgestelde periode: de dag na de vorige export tot het einde van de vorige maand.
 */
public record AccountingExportPreviewDto(LocalDate periodFrom, LocalDate periodUntil, LocalDate suggestedFrom,
                                         LocalDate suggestedUntil, List<Part> parts, int itemCount, int correctionCount) {

    /** @param type purchase_invoice, supplier_payment, booking, booker_payment of price_change */
    public record Part(String type, int newCount, int correctionCount) {
    }
}
