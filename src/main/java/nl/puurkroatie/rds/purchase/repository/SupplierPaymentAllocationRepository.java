package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.SupplierPaymentAllocation;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentAllocationId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface SupplierPaymentAllocationRepository extends JpaRepository<SupplierPaymentAllocation, SupplierPaymentAllocationId> {

    /** Allocaties van de termijnen van deze inkoopposten, met hun betaling. */
    @Query("SELECT a FROM SupplierPaymentAllocation a JOIN FETCH a.supplierPayment JOIN FETCH a.installment i "
            + "WHERE i.bookingCost.bookingCostId IN :bookingCostIds")
    List<SupplierPaymentAllocation> findByBookingCostIds(Collection<UUID> bookingCostIds);

    @Query("SELECT a FROM SupplierPaymentAllocation a JOIN FETCH a.installment "
            + "WHERE a.supplierPayment.supplierPaymentId = :supplierPaymentId")
    List<SupplierPaymentAllocation> findBySupplierPaymentId(UUID supplierPaymentId);

    @Query("SELECT COUNT(a) > 0 FROM SupplierPaymentAllocation a WHERE a.installment.bookingCost.bookingCostId = :bookingCostId")
    boolean existsForBookingCost(UUID bookingCostId);
}
