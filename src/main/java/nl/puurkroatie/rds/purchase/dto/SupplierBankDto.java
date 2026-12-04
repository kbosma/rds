package nl.puurkroatie.rds.purchase.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * De bankgegevens van een leverancier (§11.3), met een eventuele openstaande wijziging en de geschiedenis.
 *
 * @param effectiveFrom      vanaf wanneer het huidige IBAN in een betaalrun mag
 * @param waiting            het IBAN is goedgekeurd maar de wachttijd van 24 uur loopt nog
 * @param secondPersonNeeded er zijn meerdere goedkeurders: een wijziging keurt een ander goed
 */
public record SupplierBankDto(
        UUID supplierId,
        String iban,
        String bic,
        String accountHolderName,
        LocalDateTime effectiveFrom,
        boolean waiting,
        boolean nonEuro,
        SupplierBankChangeDto pendingChange,
        List<SupplierBankChangeDto> history,
        boolean secondPersonNeeded) {
}
