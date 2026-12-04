package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.SupplierPayment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

import java.util.UUID;

public interface SupplierPaymentRepository extends JpaRepository<SupplierPayment, UUID> {

    @Query("SELECT p FROM SupplierPayment p JOIN FETCH p.supplier WHERE p.paymentBatch.paymentBatchId = :batchId "
            + "ORDER BY p.supplier.name")
    List<SupplierPayment> findByBatchId(UUID batchId);

    @Query("SELECT p FROM SupplierPayment p WHERE p.paymentBatch.paymentBatchId IN :batchIds")
    List<SupplierPayment> findByBatchIds(Collection<UUID> batchIds);

    /** Overboekingen met deze betaalkenmerken, met leverancier en betaalrun (voor het afletteren, §9). */
    @Query("SELECT p FROM SupplierPayment p JOIN FETCH p.supplier LEFT JOIN FETCH p.paymentBatch "
            + "WHERE p.tenantOrganization = :organizationId AND p.endToEndId IN :endToEndIds")
    List<SupplierPayment> findByEndToEndIds(UUID organizationId, Collection<String> endToEndIds);

    /** Verstuurde overboekingen die nog niet op het afschrift zijn gevonden (voorstellen bij "nog te koppelen"). */
    @Query("SELECT p FROM SupplierPayment p JOIN FETCH p.supplier JOIN FETCH p.paymentBatch b "
            + "WHERE p.tenantOrganization = :organizationId "
            + "AND p.status = nl.puurkroatie.rds.purchase.entity.SupplierPaymentStatus.SENT")
    List<SupplierPayment> findSent(UUID organizationId);

    /** Datum en versie van de betaalde betalingen van een organisatie (om te bepalen wat er in een export moet). */
    @Query("SELECT new nl.puurkroatie.rds.purchase.repository.PurchaseInvoiceRepository$Version(p.supplierPaymentId, "
            + "p.paymentDate, p.createdAt, p.modifiedAt) FROM SupplierPayment p WHERE p.tenantOrganization = :organizationId "
            + "AND p.status = nl.puurkroatie.rds.purchase.entity.SupplierPaymentStatus.PAID")
    List<PurchaseInvoiceRepository.Version> findPaidVersions(UUID organizationId);

    @Query("SELECT p FROM SupplierPayment p LEFT JOIN FETCH p.supplier WHERE p.supplierPaymentId IN :ids")
    List<SupplierPayment> findWithSupplier(Collection<UUID> ids);
}
