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
}
