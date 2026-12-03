package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.BookingCostInstallment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface BookingCostInstallmentRepository extends JpaRepository<BookingCostInstallment, UUID> {

    List<BookingCostInstallment> findByBookingCostBookingCostIdOrderBySequence(UUID bookingCostId);

    @Query("SELECT i FROM BookingCostInstallment i WHERE i.bookingCost.bookingCostId IN :bookingCostIds ORDER BY i.sequence")
    List<BookingCostInstallment> findByBookingCostIds(Collection<UUID> bookingCostIds);
}
