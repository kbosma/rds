package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.BookingCost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface BookingCostRepository extends JpaRepository<BookingCost, UUID> {

    @Query("SELECT c FROM BookingCost c LEFT JOIN FETCH c.supplier WHERE c.booking.bookingId = :bookingId ORDER BY c.createdAt")
    List<BookingCost> findByBookingId(UUID bookingId);

    /** Inkoopposten op rekening van deze leveranciers, met boeking, onderdeel en leverancier (voor het aanvinken, §6.2). */
    @Query("SELECT c FROM BookingCost c JOIN FETCH c.supplier s LEFT JOIN FETCH c.booking b "
            + "LEFT JOIN FETCH b.booker LEFT JOIN FETCH c.bookingLine l LEFT JOIN FETCH l.accommodation "
            + "LEFT JOIN FETCH c.bookingActivity ba LEFT JOIN FETCH ba.activity "
            + "WHERE c.tenantOrganization = :organizationId "
            + "AND c.purchaseMethod = nl.puurkroatie.rds.purchase.entity.PurchaseMethod.ON_ACCOUNT "
            + "AND (:allSuppliers = true OR s.supplierId = :supplierId)")
    List<BookingCost> findOnAccount(UUID organizationId, UUID supplierId, boolean allSuppliers);

    @Query("SELECT c FROM BookingCost c LEFT JOIN FETCH c.supplier LEFT JOIN FETCH c.booking "
            + "WHERE c.booking.bookingId IN :bookingIds ORDER BY c.createdAt")
    List<BookingCost> findByBookingIds(java.util.Collection<UUID> bookingIds);

    /** Kosten zonder boeking (zoals administratiekosten op een verzamelfactuur), gemaakt in de periode. */
    @Query("SELECT c FROM BookingCost c LEFT JOIN FETCH c.supplier WHERE c.tenantOrganization = :organizationId "
            + "AND c.booking IS NULL AND c.createdAt >= :from AND c.createdAt < :until ORDER BY c.createdAt")
    List<BookingCost> findGeneralCreatedBetween(UUID organizationId, java.time.LocalDateTime from,
                                                java.time.LocalDateTime until);
}
