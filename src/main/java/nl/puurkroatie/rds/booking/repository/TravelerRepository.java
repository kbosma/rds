package nl.puurkroatie.rds.booking.repository;

import nl.puurkroatie.rds.booking.entity.Traveler;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface TravelerRepository extends JpaRepository<Traveler, UUID> {

    List<Traveler> findByTenantOrganization(UUID tenantOrganization);

    /**
     * Reizigers met dieetwensen (keuzes, toelichting of een vastgelegde wijziging) van wie de reis vóór
     * {@code endedBefore} eindigde. De einddatum van een boeking is de laatste einddatum van haar accommodatieregels;
     * zonder regels is er geen einddatum en wordt er niets gewist. Over alle organisaties (nachtelijke job).
     */
    @Query("""
            select t from Traveler t
            where (t.dietaryModifiedAt is not null or t.dietaryNotes is not null or size(t.dietaryRequirements) > 0)
              and (select max(l.untilDate) from BookingLine l where l.booking = t.booking) < :endedBefore
            """)
    List<Traveler> findWithDietaryOfTripsEndedBefore(@Param("endedBefore") LocalDate endedBefore);

    @Query("SELECT t FROM Traveler t WHERE t.booking.bookingId IN :bookingIds")
    List<Traveler> findByBookingIds(@Param("bookingIds") java.util.Collection<UUID> bookingIds);
}
