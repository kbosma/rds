package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.booking.entity.Booker;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.BookingActivity;
import nl.puurkroatie.rds.booking.entity.BookingStatus;
import nl.puurkroatie.rds.booking.repository.BookingRepository;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.repository.BookingCostRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * De cijfers per reis (§12.1, §12.3): verkocht, ontvangen van de boeker, ingekocht, betaald aan leveranciers en de marge
 * (vóór btw). Een reis hoort bij de periode van haar vertrekdatum. Gedeeld door de rapportage en de export.
 */
@Component
public class TripFigures {

    /** Wat verkocht is: aanvragen en offertes tellen nog niet mee. */
    public static final Set<BookingStatus> SOLD = EnumSet.of(BookingStatus.BOEKING, BookingStatus.VOORSCHOT,
            BookingStatus.BETAALD, BookingStatus.OPREIS, BookingStatus.WEERTHUIS, BookingStatus.AFGEROND);

    /** De cijfers van één reis, met de inkoopposten erbij. */
    public record Trip(Booking booking, LocalDate departure, LocalDate returnDate, String bookerName, BigDecimal sold,
                       BigDecimal received, List<CostState> costs) {

        public BigDecimal purchased() {
            return costs.stream().map(s -> s.cost().getPurchasePrice()).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public BigDecimal paid() {
            return costs.stream().map(CostState::paid).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public BigDecimal margin() {
            return sold.subtract(purchased());
        }
    }

    private final BookingRepository bookingRepository;
    private final BookingCostRepository bookingCostRepository;
    private final PurchaseLedger ledger;
    private final BookerPayments bookerPayments;

    public TripFigures(BookingRepository bookingRepository, BookingCostRepository bookingCostRepository,
                       PurchaseLedger ledger, BookerPayments bookerPayments) {
        this.bookingRepository = bookingRepository;
        this.bookingCostRepository = bookingCostRepository;
        this.ledger = ledger;
        this.bookerPayments = bookerPayments;
    }

    /** Verkochte reizen met vertrek in de periode, op vertrekdatum. */
    public List<Trip> departingBetween(UUID organizationId, LocalDate from, LocalDate until) {
        return trips(bookingRepository.findDepartingBetween(organizationId, SOLD, from, until));
    }

    /** Deze reizen (van de organisatie), op vertrekdatum. */
    public List<Trip> forBookings(UUID organizationId, java.util.Collection<UUID> bookingIds) {
        if (bookingIds.isEmpty()) {
            return List.of();
        }
        return trips(bookingRepository.findAllById(bookingIds).stream()
                .filter(b -> organizationId.equals(b.getTenantOrganization()))
                .toList());
    }

    private List<Trip> trips(List<Booking> bookings) {
        if (bookings.isEmpty()) {
            return List.of();
        }
        List<BookingCost> costs = bookingCostRepository.findByBookingIds(bookings.stream().map(Booking::getBookingId).toList());
        Map<UUID, List<CostState>> costsPerBooking = ledger.load(costs).stream()
                .collect(Collectors.groupingBy(s -> s.cost().getBooking().getBookingId()));
        return bookings.stream()
                .map(b -> new Trip(b, departure(b), returnDate(b), bookerName(b.getBooker()), b.getTotalSum(),
                        bookerPayments.received(b.getBookingId()), costsPerBooking.getOrDefault(b.getBookingId(), List.of())))
                .sorted(Comparator.comparing(Trip::departure, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(t -> t.booking().getBookingNumber(), Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    /** Marge als percentage van de verkoop, met één decimaal; leeg als er niets verkocht is. */
    public static BigDecimal percentage(BigDecimal margin, BigDecimal sold) {
        return sold.signum() == 0 ? null
                : margin.multiply(BigDecimal.valueOf(100)).divide(sold, 1, RoundingMode.HALF_UP);
    }

    public static String bookerName(Booker booker) {
        if (booker == null) {
            return null;
        }
        String name = Stream.of(booker.getFirstname(), booker.getPrefix(), booker.getLastname())
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.joining(" "));
        return name.isEmpty() ? null : name;
    }

    private static LocalDate departure(Booking booking) {
        LocalDate fromLines = booking.getFromDate();
        LocalDate fromActivities = activityDates(booking).min(Comparator.naturalOrder()).orElse(null);
        return fromLines != null ? fromLines : fromActivities;
    }

    private static LocalDate returnDate(Booking booking) {
        return Stream.concat(Stream.ofNullable(booking.getUntilDate()), activityDates(booking))
                .max(Comparator.naturalOrder())
                .orElse(null);
    }

    private static Stream<LocalDate> activityDates(Booking booking) {
        return booking.getBookingActivities() == null ? Stream.empty()
                : booking.getBookingActivities().stream().map(BookingActivity::getActivityDate).filter(Objects::nonNull);
    }
}
