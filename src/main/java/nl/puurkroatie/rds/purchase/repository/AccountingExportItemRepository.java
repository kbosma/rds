package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.AccountingExportItem;
import nl.puurkroatie.rds.purchase.entity.AccountingExportItemId;
import nl.puurkroatie.rds.purchase.entity.ExportItemType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface AccountingExportItemRepository extends JpaRepository<AccountingExportItem, AccountingExportItemId> {

    /** De laatst geëxporteerde versie van een onderdeel. */
    record Exported(ExportItemType itemType, UUID itemId, LocalDateTime itemVersion) {
    }

    @Query("SELECT new nl.puurkroatie.rds.purchase.repository.AccountingExportItemRepository$Exported("
            + "i.id.itemType, i.id.itemId, MAX(i.itemVersion)) FROM AccountingExportItem i, AccountingExport e "
            + "WHERE e.accountingExportId = i.id.accountingExportId AND e.tenantOrganization = :organizationId "
            + "GROUP BY i.id.itemType, i.id.itemId")
    List<Exported> findExported(UUID organizationId);
}
