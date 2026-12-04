package nl.puurkroatie.rds.purchase.controller;

import nl.puurkroatie.rds.purchase.dto.OpenCostDto;
import nl.puurkroatie.rds.purchase.service.PurchaseInvoiceService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Open inkoopposten om aan te vinken bij het invoeren van een factuur, met het zoekveld (§6.2). */
@RestController
@RequestMapping("/api/booking-costs/open")
public class OpenCostController {

    private final PurchaseInvoiceService invoiceService;

    public OpenCostController(PurchaseInvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('PURCHASE_INVOICE_CREATE', 'PURCHASE_INVOICE_UPDATE')")
    public List<OpenCostDto> openCosts(@RequestParam UUID supplierId,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate until,
                                       @RequestParam(required = false) String q,
                                       @RequestParam(defaultValue = "false") boolean otherSuppliers,
                                       @RequestParam(required = false) UUID invoiceId) {
        return invoiceService.openCosts(supplierId, from, until, q, otherSuppliers, invoiceId);
    }
}
