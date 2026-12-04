package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.PurchaseInvoice;
import nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface PurchaseInvoiceRepository extends JpaRepository<PurchaseInvoice, UUID> {

    /** Een factuur in de lijst, zonder het bestand (dat kan groot zijn). */
    record Summary(UUID purchaseInvoiceId, UUID supplierId, String supplierName, String invoiceNumber,
                   LocalDate invoiceDate, LocalDate dueDate, BigDecimal totalAmount, PurchaseInvoiceStatus status,
                   String fileName, LocalDateTime createdAt, UUID createdBy) {
    }

    String SUMMARY = "SELECT new nl.puurkroatie.rds.purchase.repository.PurchaseInvoiceRepository$Summary("
            + "i.purchaseInvoiceId, s.supplierId, s.name, i.invoiceNumber, i.invoiceDate, i.dueDate, i.totalAmount, "
            + "i.status, i.fileName, i.createdAt, i.createdBy) FROM PurchaseInvoice i JOIN i.supplier s ";

    @Query(SUMMARY + "WHERE i.tenantOrganization = :organizationId ORDER BY i.invoiceDate DESC, i.createdAt DESC")
    List<Summary> findSummaries(UUID organizationId);

    @Query(SUMMARY + "ORDER BY i.invoiceDate DESC, i.createdAt DESC")
    List<Summary> findAllSummaries();

    @Query("SELECT COUNT(i) > 0 FROM PurchaseInvoice i WHERE i.tenantOrganization = :organizationId "
            + "AND i.supplier.supplierId = :supplierId AND LOWER(i.invoiceNumber) = LOWER(:invoiceNumber) "
            + "AND i.purchaseInvoiceId <> :exceptId")
    boolean existsNumber(UUID organizationId, UUID supplierId, String invoiceNumber, UUID exceptId);

    /** Datum en versie van een onderdeel, zonder het onderdeel zelf (om te bepalen wat er in een export moet). */
    record Version(UUID id, LocalDate date, LocalDateTime createdAt, LocalDateTime modifiedAt) {
    }

    @Query("SELECT new nl.puurkroatie.rds.purchase.repository.PurchaseInvoiceRepository$Version(i.purchaseInvoiceId, "
            + "i.invoiceDate, i.createdAt, i.modifiedAt) FROM PurchaseInvoice i WHERE i.tenantOrganization = :organizationId "
            + "AND i.status = nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceStatus.APPROVED")
    List<Version> findApprovedVersions(UUID organizationId);
}
