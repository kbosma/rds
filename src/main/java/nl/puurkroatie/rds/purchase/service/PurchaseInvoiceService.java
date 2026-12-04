package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.OpenCostDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseInvoiceDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseInvoiceListItemDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseInvoiceSaveDto;
import nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Inkoopfacturen en verzamelfacturen: invoeren door aan te vinken, controleren, goedkeuren en vrijgeven (§6). */
public interface PurchaseInvoiceService {

    List<PurchaseInvoiceListItemDto> findAll(PurchaseInvoiceStatus status);

    PurchaseInvoiceDto findById(UUID id);

    PurchaseInvoiceDto create(PurchaseInvoiceSaveDto dto);

    /** Kop en regels wijzigen; de factuur gaat (weer) in invoer. Niet meer na goedkeuring. */
    PurchaseInvoiceDto update(UUID id, PurchaseInvoiceSaveDto dto);

    void delete(UUID id);

    PurchaseInvoiceDto attachFile(UUID id, InvoiceFile file);

    InvoiceFile file(UUID id);

    /** Klaar voor goedkeuring: alle regels gekoppeld en samen precies het totaalbedrag. */
    PurchaseInvoiceDto submit(UUID id);

    /**
     * Goedkeuren (vier ogen waar nodig): inkoopprijzen aanpassen op de laatste factuur, termijnen die op de factuur
     * wachtten hun vervaldatum geven, en de open termijnen vrijgeven tot het gefactureerde bedrag (§6.3).
     */
    PurchaseInvoiceDto approve(UUID id);

    PurchaseInvoiceDto reject(UUID id, String reason);

    /**
     * Open inkoopposten om aan te vinken (§6.2): van deze leverancier (of alle, als vangnet), nog niet (helemaal)
     * gefactureerd. Zonder zoektekst binnen de periode; met zoektekst over alle open posten.
     *
     * @param invoiceId de factuur die nu wordt ingevoerd (haar eigen regels tellen niet als al gefactureerd), of leeg
     */
    List<OpenCostDto> openCosts(UUID supplierId, LocalDate from, LocalDate until, String query,
                                boolean otherSuppliers, UUID invoiceId);

    record InvoiceFile(byte[] content, String fileName, String contentType) {
    }
}
