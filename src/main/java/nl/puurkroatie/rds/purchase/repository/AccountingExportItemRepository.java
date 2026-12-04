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

    /** Een onderdeel zoals het in één export zat. */
    record Exported(ExportItemType itemType, UUID itemId, LocalDateTime itemVersion, boolean withdrawn,
                    LocalDateTime exportedAt) {
    }

    /** Alle geëxporteerde onderdelen van een organisatie; per onderdeel telt de laatste export. */
    @Query("SELECT new nl.puurkroatie.rds.purchase.repository.AccountingExportItemRepository$Exported("
            + "i.id.itemType, i.id.itemId, i.itemVersion, i.withdrawn, e.createdAt) FROM AccountingExportItem i, AccountingExport e "
            + "WHERE e.accountingExportId = i.id.accountingExportId AND e.tenantOrganization = :organizationId")
    List<Exported> findExported(UUID organizationId);

    /** Of dit onderdeel ooit is geëxporteerd. */
    @Query("SELECT COUNT(i) > 0 FROM AccountingExportItem i WHERE i.id.itemType = :itemType AND i.id.itemId = :itemId")
    boolean isExported(ExportItemType itemType, UUID itemId);
}
