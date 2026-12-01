package nl.puurkroatie.rds.booking.service.impl;

import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.dto.TravelerDto;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.BookingStatus;
import nl.puurkroatie.rds.booking.entity.DietaryRequirement;
import nl.puurkroatie.rds.booking.entity.DietarySource;
import nl.puurkroatie.rds.booking.entity.Traveler;
import nl.puurkroatie.rds.booking.mapper.TravelerMapper;
import nl.puurkroatie.rds.booking.repository.BookingRepository;
import nl.puurkroatie.rds.booking.repository.TravelerRepository;
import nl.puurkroatie.rds.common.InvalidEnumValueException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Dieetwensen in TravelerServiceImpl: tekstwaarden naar de vaste lijst, lege toelichting = geen, en "wanneer en door
 * wie gewijzigd" verandert alleen bij een echte wijziging (zodat een wijziging door de boeker zichtbaar blijft).
 */
@ExtendWith(MockitoExtension.class)
class TravelerServiceImplTest {

    private static final UUID ORG_ID = UUID.fromString("a1000000-0000-0000-0000-000000000001");
    private static final UUID BOOKING_ID = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    private static final UUID TRAVELER_ID = UUID.fromString("c0000000-0000-0000-0000-000000000001");
    private static final ZoneId ZONE = ZoneId.of("Europe/Amsterdam");
    private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");
    private static final LocalDateTime EARLIER = LocalDateTime.of(2026, 10, 1, 9, 30);

    @Mock
    private TravelerRepository travelerRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private TravelerMapper travelerMapper;
    @Captor
    private ArgumentCaptor<Traveler> travelerCaptor;

    private TravelerServiceImpl service;
    private Booking booking;

    @BeforeEach
    void setUp() {
        service = new TravelerServiceImpl(travelerRepository, bookingRepository, travelerMapper, Clock.fixed(NOW, ZONE));
        booking = new Booking(BOOKING_ID, null, "BK-2026-001", BookingStatus.BOEKING, false, null, null, null, ORG_ID);
        TenantContext.setOrganizationId(ORG_ID);
        TenantContext.setAuthorities(Set.of());
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        lenient().when(travelerRepository.save(any(Traveler.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private static TravelerDto dto(List<String> requirements, String notes) {
        return new TravelerDto(null, BOOKING_ID, "Linda", null, "Berg", null, null, null,
                requirements, notes, null, null, null, null);
    }

    /** Bestaande reiziger zoals uit de database: met organisatie (die zet normaal @PrePersist). */
    private Traveler existing(Set<DietaryRequirement> requirements, String notes, LocalDateTime at, DietarySource by) {
        Traveler traveler = new Traveler(TRAVELER_ID, booking, "Linda", null, "Berg", null, null, null,
                requirements, notes, at, by);
        ReflectionTestUtils.setField(traveler, "tenantOrganization", ORG_ID);
        return traveler;
    }

    @Test
    void create_withRequirements_storesThemAndRecordsEmployeeNow() {
        service.create(dto(List.of("noten", "VEGETARISCH"), "  geen sesamolie  "));

        verify(travelerRepository).save(travelerCaptor.capture());
        Traveler saved = travelerCaptor.getValue();
        assertEquals(EnumSet.of(DietaryRequirement.VEGETARISCH, DietaryRequirement.NOTEN), saved.getDietaryRequirements());
        assertEquals("geen sesamolie", saved.getDietaryNotes());
        assertEquals(DietarySource.EMPLOYEE, saved.getDietaryModifiedBy());
        assertEquals(LocalDateTime.ofInstant(NOW, ZONE), saved.getDietaryModifiedAt());
    }

    @Test
    void create_withoutRequirementsOrNotes_recordsNoSource() {
        service.create(dto(null, "   "));

        verify(travelerRepository).save(travelerCaptor.capture());
        Traveler saved = travelerCaptor.getValue();
        assertTrue(saved.getDietaryRequirements().isEmpty());
        assertNull(saved.getDietaryNotes());
        assertNull(saved.getDietaryModifiedBy());
        assertNull(saved.getDietaryModifiedAt());
    }

    @Test
    void create_withUnknownRequirement_isRejected() {
        assertThrows(InvalidEnumValueException.class, () -> service.create(dto(List.of("paleo"), null)));
        verify(travelerRepository, never()).save(any());
    }

    @Test
    void update_withUnchangedDiet_keepsTheEarlierChangeByTheBooker() {
        when(travelerRepository.findById(TRAVELER_ID)).thenReturn(Optional.of(
                existing(EnumSet.of(DietaryRequirement.GLUTEN), "zonder tarwe", EARLIER, DietarySource.BOOKER)));

        service.update(TRAVELER_ID, dto(List.of("gluten"), "zonder tarwe"));

        verify(travelerRepository).save(travelerCaptor.capture());
        assertEquals(DietarySource.BOOKER, travelerCaptor.getValue().getDietaryModifiedBy());
        assertEquals(EARLIER, travelerCaptor.getValue().getDietaryModifiedAt());
    }

    @Test
    void update_withChangedDiet_recordsEmployeeNow() {
        when(travelerRepository.findById(TRAVELER_ID)).thenReturn(Optional.of(
                existing(EnumSet.of(DietaryRequirement.GLUTEN), null, EARLIER, DietarySource.BOOKER)));

        service.update(TRAVELER_ID, dto(List.of("gluten", "lactose"), null));

        verify(travelerRepository).save(travelerCaptor.capture());
        Traveler saved = travelerCaptor.getValue();
        assertEquals(EnumSet.of(DietaryRequirement.GLUTEN, DietaryRequirement.LACTOSE), saved.getDietaryRequirements());
        assertEquals(DietarySource.EMPLOYEE, saved.getDietaryModifiedBy());
        assertEquals(LocalDateTime.ofInstant(NOW, ZONE), saved.getDietaryModifiedAt());
    }

    @Test
    void update_clearingTheDiet_countsAsAChange() {
        when(travelerRepository.findById(TRAVELER_ID)).thenReturn(Optional.of(
                existing(EnumSet.of(DietaryRequirement.HALAL), null, EARLIER, DietarySource.BOOKER)));

        service.update(TRAVELER_ID, dto(List.of(), null));

        verify(travelerRepository).save(travelerCaptor.capture());
        assertTrue(travelerCaptor.getValue().getDietaryRequirements().isEmpty());
        assertEquals(DietarySource.EMPLOYEE, travelerCaptor.getValue().getDietaryModifiedBy());
    }
}
