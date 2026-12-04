package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.AccountingExport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface AccountingExportRepository extends JpaRepository<AccountingExport, UUID> {

    /** Een export in de lijst, zonder het zipbestand. */
    record Summary(UUID accountingExportId, LocalDate periodFrom, LocalDate periodUntil, String format, String fileName,
                   int itemCount, int correctionCount, LocalDateTime createdAt, UUID createdBy) {
    }

    @Query("SELECT new nl.puurkroatie.rds.purchase.repository.AccountingExportRepository$Summary(e.accountingExportId, "
            + "e.periodFrom, e.periodUntil, e.format, e.fileName, e.itemCount, e.correctionCount, e.createdAt, e.createdBy) "
            + "FROM AccountingExport e WHERE e.tenantOrganization = :organizationId ORDER BY e.createdAt DESC")
    List<Summary> findSummaries(UUID organizationId);

    @Query("SELECT MAX(e.createdAt) FROM AccountingExport e WHERE e.tenantOrganization = :organizationId")
    LocalDateTime findLastCreatedAt(UUID organizationId);

    @Query("SELECT MAX(e.periodUntil) FROM AccountingExport e WHERE e.tenantOrganization = :organizationId")
    LocalDate findLastPeriodUntil(UUID organizationId);
}
