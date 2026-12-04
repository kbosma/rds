package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.BookingCostPriceChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface BookingCostPriceChangeRepository extends JpaRepository<BookingCostPriceChange, UUID> {

    @Query("SELECT p FROM BookingCostPriceChange p WHERE p.bookingCost.bookingCostId IN :bookingCostIds ORDER BY p.createdAt")
    List<BookingCostPriceChange> findByBookingCostIds(Collection<UUID> bookingCostIds);

    /** Alle prijswijzigingen van een organisatie, met inkooppost, boeking, leverancier en factuur (voor de export). */
    @Query("SELECT p FROM BookingCostPriceChange p JOIN FETCH p.bookingCost c LEFT JOIN FETCH c.booking "
            + "LEFT JOIN FETCH c.supplier LEFT JOIN FETCH p.purchaseInvoice WHERE p.tenantOrganization = :organizationId "
            + "ORDER BY p.createdAt")
    List<BookingCostPriceChange> findByOrganization(UUID organizationId);
}
