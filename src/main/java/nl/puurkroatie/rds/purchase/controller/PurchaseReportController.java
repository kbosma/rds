package nl.puurkroatie.rds.purchase.controller;

import nl.puurkroatie.rds.purchase.dto.PeriodReportDto;
import nl.puurkroatie.rds.purchase.dto.SupplierReportDto;
import nl.puurkroatie.rds.purchase.service.PurchaseReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Rapportage inkoop (§12.2, §12.3, §15): per leverancier en per periode. */
@RestController
@RequestMapping("/api/reports/purchase")
public class PurchaseReportController {

    private final PurchaseReportService reportService;

    public PurchaseReportController(PurchaseReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/suppliers")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_READ')")
    public SupplierReportDto bySupplier(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate until) {
        return reportService.bySupplier(from, until);
    }

    @GetMapping("/period")
    @PreAuthorize("hasAuthority('PURCHASE_READ')")
    public PeriodReportDto byPeriod(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate until) {
        return reportService.byPeriod(from, until);
    }
}
