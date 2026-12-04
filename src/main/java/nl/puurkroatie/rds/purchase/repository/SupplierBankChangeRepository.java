package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.BankChangeStatus;
import nl.puurkroatie.rds.purchase.entity.SupplierBankChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface SupplierBankChangeRepository extends JpaRepository<SupplierBankChange, UUID> {

    List<SupplierBankChange> findBySupplierSupplierIdOrderByCreatedAtDesc(UUID supplierId);

    boolean existsBySupplierSupplierIdAndStatus(UUID supplierId, BankChangeStatus status);

    @Query("SELECT c FROM SupplierBankChange c JOIN FETCH c.supplier WHERE c.tenantOrganization = :organizationId "
            + "AND c.status = :status ORDER BY c.createdAt")
    List<SupplierBankChange> findByOrganizationAndStatus(UUID organizationId, BankChangeStatus status);
}
