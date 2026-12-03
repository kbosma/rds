package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.SupplierPaymentRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface SupplierPaymentRuleRepository extends JpaRepository<SupplierPaymentRule, UUID> {

    List<SupplierPaymentRule> findBySupplierSupplierIdOrderBySequence(UUID supplierId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM SupplierPaymentRule r WHERE r.supplier.supplierId = :supplierId")
    void deleteBySupplierId(UUID supplierId);
}
