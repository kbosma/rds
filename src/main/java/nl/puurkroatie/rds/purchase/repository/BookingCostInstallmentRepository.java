package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.BookingCostInstallment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface BookingCostInstallmentRepository extends JpaRepository<BookingCostInstallment, UUID> {

    List<BookingCostInstallment> findByBookingCostBookingCostIdOrderBySequence(UUID bookingCostId);

    @Query("SELECT i FROM BookingCostInstallment i WHERE i.bookingCost.bookingCostId IN :bookingCostIds ORDER BY i.sequence")
    List<BookingCostInstallment> findByBookingCostIds(Collection<UUID> bookingCostIds);

    /**
     * Kandidaten voor een betaalrun (§7.1): vrijgegeven, niet vervallen, niet meer wachtend op een factuur, vervallen
     * op of vóór {@code payUntil}, van een inkooppost op rekening. Of er nog iets te betalen is, volgt uit de allocaties.
     */
    @Query("SELECT i FROM BookingCostInstallment i JOIN FETCH i.bookingCost c JOIN FETCH c.supplier "
            + "LEFT JOIN FETCH c.booking WHERE i.tenantOrganization = :organizationId AND i.releasedAt IS NOT NULL "
            + "AND i.cancelled = false AND i.awaitingInvoice = false AND i.dueDate <= :payUntil "
            + "AND c.purchaseMethod = nl.puurkroatie.rds.purchase.entity.PurchaseMethod.ON_ACCOUNT "
            + "ORDER BY i.dueDate, i.sequence")
    List<BookingCostInstallment> findPayable(UUID organizationId, LocalDate payUntil);

    /** Niet-vervallen termijnen op rekening van een leverancier (om een afschrijving aan te koppelen, §9). */
    @Query("SELECT i FROM BookingCostInstallment i JOIN FETCH i.bookingCost c JOIN FETCH c.supplier s "
            + "LEFT JOIN FETCH c.booking WHERE i.tenantOrganization = :organizationId AND s.supplierId = :supplierId "
            + "AND i.cancelled = false "
            + "AND c.purchaseMethod = nl.puurkroatie.rds.purchase.entity.PurchaseMethod.ON_ACCOUNT "
            + "ORDER BY i.dueDate, i.sequence")
    List<BookingCostInstallment> findActiveForSupplier(UUID organizationId, UUID supplierId);
}
