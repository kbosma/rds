package nl.puurkroatie.rds.booking.repository;

import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID>, BookingRepositoryCustom {

    List<Booking> findByTenantOrganization(UUID tenantOrganization);

    /**
     * Boekingen met een vertrekdatum in de periode: de vroegste datum van een overnachting, of anders van een activiteit
     * (voor de rapportage en de export naar de boekhouding, §12.3, §13.4).
     */
    @Query("SELECT b FROM Booking b LEFT JOIN FETCH b.booker WHERE b.tenantOrganization = :organizationId "
            + "AND b.bookingStatus IN :statuses AND COALESCE("
            + "(SELECT MIN(l.fromDate) FROM BookingLine l WHERE l.booking = b), "
            + "(SELECT MIN(a.activityDate) FROM BookingActivity a WHERE a.booking = b)) BETWEEN :from AND :until")
    List<Booking> findDepartingBetween(@Param("organizationId") UUID organizationId,
                                       @Param("statuses") java.util.Collection<BookingStatus> statuses,
                                       @Param("from") java.time.LocalDate from,
                                       @Param("until") java.time.LocalDate until);

    @Query("SELECT b.bookingId FROM Booking b WHERE b.bookingStatus IN :statuses")
    List<UUID> findIdsByBookingStatusIn(java.util.Collection<BookingStatus> statuses);

    @Query("SELECT b.bookingId FROM Booking b WHERE b.tenantOrganization = :organizationId AND b.bookingStatus IN :statuses")
    List<UUID> findIdsByTenantOrganizationAndBookingStatusIn(UUID organizationId, java.util.Collection<BookingStatus> statuses);

    Optional<Booking> findByBookingNumberAndBookerEmailaddress(String bookingNumber, String emailaddress);

    boolean existsByBookingNumber(String bookingNumber);

    @Query("SELECT b.bookingStatus FROM Booking b WHERE b.booker.bookerId = :bookerId")
    List<nl.puurkroatie.rds.booking.entity.BookingStatus> findStatusesByBookerId(@Param("bookerId") UUID bookerId);

    @Query("SELECT b FROM Booking b " +
           "LEFT JOIN FETCH b.booker " +
           "LEFT JOIN FETCH b.travelers " +
           "WHERE b.bookingId = :bookingId")
    Optional<Booking> findByIdWithBookerAndTravelers(@Param("bookingId") UUID bookingId);

    @Query("SELECT b FROM Booking b " +
           "LEFT JOIN FETCH b.bookingLines bl " +
           "LEFT JOIN FETCH bl.accommodation " +
           "LEFT JOIN FETCH bl.supplier " +
           "WHERE b.bookingId = :bookingId")
    Optional<Booking> findByIdWithBookingLines(@Param("bookingId") UUID bookingId);

    @Query("SELECT b FROM Booking b " +
           "LEFT JOIN FETCH b.bookingActivities ba " +
           "LEFT JOIN FETCH ba.activity " +
           "WHERE b.bookingId = :bookingId")
    Optional<Booking> findByIdWithBookingActivities(@Param("bookingId") UUID bookingId);
}
