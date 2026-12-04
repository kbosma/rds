package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.AccountingExportCreateDto;
import nl.puurkroatie.rds.purchase.dto.AccountingExportDto;
import nl.puurkroatie.rds.purchase.dto.AccountingExportPreviewDto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** De export naar de boekhouding (§13.4). */
public interface AccountingExportService {

    List<AccountingExportDto> findAll();

    AccountingExportPreviewDto preview(LocalDate from, LocalDate until);

    AccountingExportDto create(AccountingExportCreateDto dto);

    ExportDownload file(UUID id);

    record ExportDownload(byte[] content, String fileName) {
    }
}
