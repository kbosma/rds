package nl.puurkroatie.rds.bookerportal.service;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.BookingLine;
import nl.puurkroatie.rds.booking.entity.BookingStatus;
import nl.puurkroatie.rds.booking.entity.DietaryRequirement;
import nl.puurkroatie.rds.booking.entity.DietarySource;
import nl.puurkroatie.rds.booking.entity.Traveler;
import nl.puurkroatie.rds.booking.repository.BookingRepository;
import nl.puurkroatie.rds.booking.repository.TravelerRepository;
import nl.puurkroatie.rds.bookerportal.dto.PortalDietaryDto;
import nl.puurkroatie.rds.bookerportal.dto.PortalDietaryUpdateDto;
import nl.puurkroatie.rds.bookingstatus.entity.Notification;
import nl.puurkroatie.rds.bookingstatus.entity.NotificationKind;
import nl.puurkroatie.rds.bookingstatus.repository.NotificationRepository;
import nl.puurkroatie.rds.common.InvalidEnumValueException;
import nl.puurkroatie.rds.settings.entity.OrganizationSettings;
import nl.puurkroatie.rds.settings.service.OrganizationSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * BookerPortalDietaryService met een vaste klok: de termijn (X dagen vóór vertrek is dicht), alleen bij een echte
 * wijziging opslaan, en één openstaande melding per boeking.
 */
@ExtendWith(MockitoExtension.class)
class BookerPortalDietaryServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Amsterdam");
    private static final UUID ORG_ID = UUID.fromString("a1000000-0000-0000-0000-000000000001");
    private static final UUID BOOKING_ID = UUID.fromString("01000000-0000-0000-0000-000000000001");
    private static final UUID TRAVELER_ID = UUID.fromString("03000000-0000-0000-0000-000000000001");
    private static final LocalDate DEPARTURE = LocalDate.of(2027, 7, 1);

    @Mock private BookingRepository bookingRepository;
    @Mock private TravelerRepository travelerRepository;
    @Mock private OrganizationSettingsService settingsService;
    @Mock private NotificationRepository notificationRepository;

    private Booking booking;

    @BeforeEach
    void setUp() {
        booking = new Booking(BOOKING_ID, null, "BK-2027-001", BookingStatus.BOEKING, false, null, null, null, ORG_ID);
        BookingLine line = mock(BookingLine.class);
        lenient().when(line.getFromDate()).thenReturn(DEPARTURE);
        ReflectionTestUtils.setField(booking, "bookingLines", new ArrayList<>(List.of(line)));
        Traveler traveler = new Traveler(TRAVELER_ID, booking, "Inge", "van", "Houten", null, null, null,
                EnumSet.noneOf(DietaryRequirement.class), null, null, null);
        ReflectionTestUtils.setField(booking, "travelers", new ArrayList<>(List.of(traveler)));
        lenient().when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        lenient().when(travelerRepository.findById(TRAVELER_ID)).thenReturn(Optional.of(traveler));
        // standaardinstellingen: 14 dagen
        lenient().when(settingsService.forOrganization(ORG_ID)).thenReturn(OrganizationSettings.defaults(ORG_ID));
    }

    private BookerPortalDietaryService serviceOn(LocalDate today) {
        Clock clock = Clock.fixed(today.atTime(12, 0).atZone(ZONE).toInstant(), ZONE);
        return new BookerPortalDietaryService(bookingRepository, travelerRepository, settingsService, notificationRepository, clock);
    }

    private static PortalDietaryUpdateDto update(List<String> requirements, String notes) {
        return new PortalDietaryUpdateDto(requirements, notes);
    }

    // --- termijn ---

    @Test
    void lastChangeDate_isDepartureMinusTheSettingPlusOneDay() {
        PortalDietaryDto dto = serviceOn(LocalDate.of(2027, 6, 1)).find(BOOKING_ID);

        assertEquals(LocalDate.of(2027, 6, 16), dto.lastChangeDate()); // 1 juli - 15 dagen
        assertTrue(dto.changeable());
    }

    @Test
    void onTheLastChangeDate_changingIsStillPossible_theDayAfterNot() {
        assertTrue(serviceOn(LocalDate.of(2027, 6, 16)).find(BOOKING_ID).changeable());
        assertFalse(serviceOn(LocalDate.of(2027, 6, 17)).find(BOOKING_ID).changeable());
    }

    @Test
    void withZeroDays_theDayBeforeDepartureIsTheLastDay() {
        when(settingsService.forOrganization(ORG_ID))
                .thenReturn(new OrganizationSettings(ORG_ID, null, null, 30, 12, 6, null, 0));

        PortalDietaryDto dto = serviceOn(LocalDate.of(2027, 6, 30)).find(BOOKING_ID);

        assertEquals(LocalDate.of(2027, 6, 30), dto.lastChangeDate());
        assertTrue(dto.changeable());
    }

    @Test
    void withoutDepartureDate_changingIsAlwaysPossible() {
        ReflectionTestUtils.setField(booking, "bookingLines", new ArrayList<>());

        PortalDietaryDto dto = serviceOn(LocalDate.of(2030, 1, 1)).find(BOOKING_ID);

        assertNull(dto.lastChangeDate());
        assertTrue(dto.changeable());
    }

    @Test
    void afterTheLastChangeDate_updateIsRefused() {
        BookerPortalDietaryService service = serviceOn(LocalDate.of(2027, 6, 17));

        assertThrows(DietaryChangeClosedException.class,
                () -> service.update(BOOKING_ID, TRAVELER_ID, update(List.of("gluten"), null)));
        verify(travelerRepository, never()).save(any());
        verify(notificationRepository, never()).save(any());
    }

    // --- opslaan en melding ---

    @Test
    void update_savesTheDietAsChangedByTheBooker_andNotifiesTheEmployee() {
        serviceOn(LocalDate.of(2027, 6, 1))
                .update(BOOKING_ID, TRAVELER_ID, update(List.of("gluten", "vegetarisch"), " zonder tarwe "));

        ArgumentCaptor<Traveler> saved = ArgumentCaptor.forClass(Traveler.class);
        verify(travelerRepository).save(saved.capture());
        assertEquals(EnumSet.of(DietaryRequirement.VEGETARISCH, DietaryRequirement.GLUTEN), saved.getValue().getDietaryRequirements());
        assertEquals("zonder tarwe", saved.getValue().getDietaryNotes());
        assertEquals(DietarySource.BOOKER, saved.getValue().getDietaryModifiedBy());
        assertEquals("Inge", saved.getValue().getFirstname()); // de rest van de reiziger blijft

        ArgumentCaptor<Notification> notification = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notification.capture());
        assertEquals(NotificationKind.DIEETWENSEN_GEWIJZIGD, notification.getValue().getKind());
        assertEquals("Dieetwensen gewijzigd door de boeker (BK-2027-001)", notification.getValue().getTitle());
    }

    @Test
    void update_withAnOpenNotification_addsNoSecondOne() {
        when(notificationRepository.existsByBookingBookingIdAndKindAndHandledFalse(BOOKING_ID, NotificationKind.DIEETWENSEN_GEWIJZIGD))
                .thenReturn(true);

        serviceOn(LocalDate.of(2027, 6, 1)).update(BOOKING_ID, TRAVELER_ID, update(List.of("halal"), null));

        verify(travelerRepository).save(any());
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void update_withoutChange_savesNothingAndNotifiesNobody() {
        serviceOn(LocalDate.of(2027, 6, 1)).update(BOOKING_ID, TRAVELER_ID, update(List.of(), "   "));

        verify(travelerRepository, never()).save(any());
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void update_travelerOfAnotherBooking_isNotFound() {
        Booking other = new Booking(UUID.randomUUID(), null, "BK-X", BookingStatus.BOEKING, false, null, null, null, ORG_ID);
        Traveler stranger = new Traveler(TRAVELER_ID, other, "Jeroen", null, "Bakker", null, null, null, null, null, null, null);
        when(travelerRepository.findById(TRAVELER_ID)).thenReturn(Optional.of(stranger));

        assertThrows(EntityNotFoundException.class,
                () -> serviceOn(LocalDate.of(2027, 6, 1)).update(BOOKING_ID, TRAVELER_ID, update(List.of("gluten"), null)));
        verify(travelerRepository, never()).save(any());
    }

    @Test
    void update_unknownValue_isRejected() {
        assertThrows(InvalidEnumValueException.class,
                () -> serviceOn(LocalDate.of(2027, 6, 1)).update(BOOKING_ID, TRAVELER_ID, update(List.of("paleo"), null)));
        verify(travelerRepository, never()).save(any());
    }
}
