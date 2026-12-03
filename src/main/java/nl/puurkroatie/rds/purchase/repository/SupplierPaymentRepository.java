package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.SupplierPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SupplierPaymentRepository extends JpaRepository<SupplierPayment, UUID> {
}
