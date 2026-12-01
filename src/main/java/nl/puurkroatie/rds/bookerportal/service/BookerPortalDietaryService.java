package nl.puurkroatie.rds.bookerportal.service;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.DietaryRequirement;
import nl.puurkroatie.rds.booking.entity.DietarySource;
import nl.puurkroatie.rds.booking.entity.Traveler;
import nl.puurkroatie.rds.booking.repository.BookingRepository;
import nl.puurkroatie.rds.booking.repository.TravelerRepository;
import nl.puurkroatie.rds.booking.service.DietaryInput;
import nl.puurkroatie.rds.bookerportal.dto.PortalDietaryDto;
import nl.puurkroatie.rds.bookerportal.dto.PortalDietaryUpdateDto;
import nl.puurkroatie.rds.bookerportal.dto.PortalTravelerDietaryDto;
import nl.puurkroatie.rds.bookingstatus.entity.Notification;
import nl.puurkroatie.rds.bookingstatus.entity.NotificationKind;
import nl.puurkroatie.rds.bookingstatus.repository.NotificationRepository;
import nl.puurkroatie.rds.settings.service.OrganizationSettingsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Dieetwensen in het boekerportaal: de boeker ziet en wijzigt die van de reizigers van de eigen boeking (de boeking
 * komt uit het token, nooit uit de aanroep). Wijzigen kan tot een aantal dagen vóór vertrek, in te stellen per
 * organisatie. Bij een echte wijziging krijgt de medewerker één melding per boeking (zolang die openstaat).
 */
@Service
@Transactional
public class BookerPortalDietaryService {

    static final String NOTIFICATION_TITLE = "Dieetwensen gewijzigd door de boeker";

    private final BookingRepository bookingRepository;
    private final TravelerRepository travelerRepository;
    private final OrganizationSettingsService settingsService;
    private final NotificationRepository notificationRepository;
    private final Clock clock;

    public BookerPortalDietaryService(BookingRepository bookingRepository, TravelerRepository travelerRepository,
                                      OrganizationSettingsService settingsService,
                                      NotificationRepository notificationRepository, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.travelerRepository = travelerRepository;
        this.settingsService = settingsService;
        this.notificationRepository = notificationRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PortalDietaryDto find(UUID bookingId) {
        return toDto(booking(bookingId));
    }

    /**
     * Slaat de dieetwensen van één reiziger op.
     *
     * @throws EntityNotFoundException      als de reiziger niet bij de eigen boeking hoort (404: niets prijsgeven)
     * @throws DietaryChangeClosedException als de termijn om te wijzigen voorbij is
     */
    public PortalDietaryDto update(UUID bookingId, UUID travelerId, PortalDietaryUpdateDto dto) {
        Booking booking = booking(bookingId);
        Traveler traveler = travelerRepository.findById(travelerId)
                .filter(t -> t.getBooking().getBookingId().equals(bookingId))
                .orElseThrow(() -> new EntityNotFoundException("Traveler not found"));
        LocalDate lastChangeDate = lastChangeDate(booking);
        if (!changeable(lastChangeDate)) {
            throw new DietaryChangeClosedException(lastChangeDate);
        }

        Set<DietaryRequirement> requirements = DietaryInput.requirements(dto.dietaryRequirements());
        String notes = DietaryInput.notes(dto.dietaryNotes());
        boolean changed = !requirements.equals(traveler.getDietaryRequirements())
                || !Objects.equals(notes, traveler.getDietaryNotes());
        if (changed) {
            LocalDateTime now = LocalDateTime.now(clock);
            travelerRepository.save(traveler.withDietary(requirements, notes, now, DietarySource.BOOKER));
            notifyEmployee(booking, now);
        }
        return toDto(booking);
    }

    /** Laatste dag waarop de boeker kan wijzigen: X dagen vóór vertrek is dicht (X = 0: tot en met de dag ervoor). */
    LocalDate lastChangeDate(Booking booking) {
        LocalDate departure = booking.getFromDate();
        if (departure == null) {
            return null;
        }
        int days = settingsService.forOrganization(booking.getTenantOrganization()).getDietaryChangeDaysBeforeDeparture();
        return departure.minusDays(days + 1L);
    }

    private boolean changeable(LocalDate lastChangeDate) {
        return lastChangeDate == null || !LocalDate.now(clock).isAfter(lastChangeDate);
    }

    /** Eén openstaande melding per boeking: past de boeker meerdere reizigers aan, dan blijft het bij één. */
    private void notifyEmployee(Booking booking, LocalDateTime at) {
        if (!notificationRepository.existsByBookingBookingIdAndKindAndHandledFalse(
                booking.getBookingId(), NotificationKind.DIEETWENSEN_GEWIJZIGD)) {
            notificationRepository.save(new Notification(booking, NotificationKind.DIEETWENSEN_GEWIJZIGD,
                    NOTIFICATION_TITLE + " (" + booking.getBookingNumber() + ")", at));
        }
    }

    private Booking booking(UUID bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new EntityNotFoundException("Booking not found"));
    }

    private PortalDietaryDto toDto(Booking booking) {
        LocalDate lastChangeDate = lastChangeDate(booking);
        List<PortalTravelerDietaryDto> travelers = booking.getTravelers().stream()
                .sorted(Comparator.comparing(Traveler::getFirstname, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(t -> new PortalTravelerDietaryDto(t.getTravelerId(), t.getFirstname(), t.getPrefix(), t.getLastname(),
                        t.getDietaryRequirements().stream().map(DietaryRequirement::toValue).toList(),
                        t.getDietaryNotes()))
                .toList();
        return new PortalDietaryDto(lastChangeDate, changeable(lastChangeDate), travelers);
    }
}
