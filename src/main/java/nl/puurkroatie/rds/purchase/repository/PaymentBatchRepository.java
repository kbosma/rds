package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.PaymentBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentBatchRepository extends JpaRepository<PaymentBatch, UUID> {

    @Query("SELECT b FROM PaymentBatch b JOIN FETCH b.bankAccount WHERE b.tenantOrganization = :organizationId "
            + "ORDER BY b.createdAt DESC")
    List<PaymentBatch> findByOrganization(UUID organizationId);

    @Query("SELECT b FROM PaymentBatch b JOIN FETCH b.bankAccount ORDER BY b.createdAt DESC")
    List<PaymentBatch> findAllWithAccount();

    boolean existsByBankAccountOrganizationBankAccountId(UUID bankAccountId);

    /** Alleen de organisatie (zonder de betaalrun in de sessie te laden), om eerst het slot te nemen. */
    @Query("SELECT b.tenantOrganization FROM PaymentBatch b WHERE b.paymentBatchId = :id")
    Optional<UUID> findOrganizationId(UUID id);
}
