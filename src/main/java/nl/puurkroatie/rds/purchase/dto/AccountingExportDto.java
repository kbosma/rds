package nl.puurkroatie.rds.purchase.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Een gemaakte export naar de boekhouding (§13.4), zonder het bestand. */
public record AccountingExportDto(UUID accountingExportId, LocalDate periodFrom, LocalDate periodUntil, String format,
                                  String fileName, int itemCount, int correctionCount, LocalDateTime createdAt,
                                  UUID createdBy, String createdByName) {
}
