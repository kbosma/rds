package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.BookingCost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface BookingCostRepository extends JpaRepository<BookingCost, UUID> {

    @Query("SELECT c FROM BookingCost c LEFT JOIN FETCH c.supplier WHERE c.booking.bookingId = :bookingId ORDER BY c.createdAt")
    List<BookingCost> findByBookingId(UUID bookingId);
}
