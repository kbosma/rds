package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.PeriodReportDto;
import nl.puurkroatie.rds.purchase.dto.SupplierReportDto;

import java.time.LocalDate;

/** Rapportage inkoop (§12.2, §12.3), over de reizen met vertrek in de periode. */
public interface PurchaseReportService {

    SupplierReportDto bySupplier(LocalDate from, LocalDate until);

    PeriodReportDto byPeriod(LocalDate from, LocalDate until);
}
