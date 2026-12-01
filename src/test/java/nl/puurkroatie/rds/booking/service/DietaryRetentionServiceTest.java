package nl.puurkroatie.rds.booking.service;

import nl.puurkroatie.rds.booking.entity.DietaryRequirement;
import nl.puurkroatie.rds.booking.entity.DietarySource;
import nl.puurkroatie.rds.booking.entity.Traveler;
import nl.puurkroatie.rds.booking.repository.TravelerRepository;
import nl.puurkroatie.rds.common.controller.AbstractControllerTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import jakarta.persistence.EntityManager;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bewaartermijn tegen de echte (test)database, want de selectie is een eigen query. BK-2026-001 eindigt op
 * 14 juli 2026 (laatste accommodatieregel): t/m 13 augustus blijven de dieetwensen, op 14 augustus zijn ze weg.
 */
class DietaryRetentionServiceTest extends AbstractControllerTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Amsterdam");
    /** Inge, BK-2026-001 (organisatie Puurkroatie). */
    private static final UUID INGE = UUID.fromString("03000000-0000-0000-0000-000000000001");
    /** Daan, zelfde boeking, zonder dieetwensen. */
    private static final UUID DAAN = UUID.fromString("03000000-0000-0000-0000-000000000002");

    @Autowired
    private TravelerRepository travelerRepository;
    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void giveIngeADiet() {
        Traveler inge = travelerRepository.findById(INGE).orElseThrow();
        travelerRepository.save(inge.withDietary(EnumSet.of(DietaryRequirement.NOTEN), "epipen mee",
                LocalDateTime.of(2026, 6, 1, 10, 0), DietarySource.BOOKER));
        entityManager.flush();
        entityManager.clear();
    }

    private int purgeOn(LocalDate today) {
        Clock clock = Clock.fixed(today.atTime(2, 30).atZone(ZONE).toInstant(), ZONE);
        int purged = new DietaryRetentionService(travelerRepository, clock).purgeExpired();
        entityManager.flush();
        entityManager.clear();
        return purged;
    }

    @Test
    void within30DaysAfterTheTrip_theDietStays() {
        assertEquals(0, purgeOn(LocalDate.of(2026, 8, 13)));

        Traveler inge = travelerRepository.findById(INGE).orElseThrow();
        assertEquals(EnumSet.of(DietaryRequirement.NOTEN), inge.getDietaryRequirements());
        assertEquals("epipen mee", inge.getDietaryNotes());
    }

    @Test
    void after30Days_theDietIsWiped_butTheTravelerStays() {
        assertTrue(purgeOn(LocalDate.of(2026, 8, 14)) >= 1);

        Traveler inge = travelerRepository.findById(INGE).orElseThrow();
        assertTrue(inge.getDietaryRequirements().isEmpty());
        assertNull(inge.getDietaryNotes());
        assertNull(inge.getDietaryModifiedAt());
        assertNull(inge.getDietaryModifiedBy());
        assertEquals("Inge", inge.getFirstname());
        assertEquals("Houten", inge.getLastname());
    }

    @Test
    void travelersWithoutDiet_areNotTouched() {
        Traveler before = travelerRepository.findById(DAAN).orElseThrow();
        LocalDateTime modifiedBefore = before.getModifiedAt();

        purgeOn(LocalDate.of(2026, 8, 14));

        assertEquals(modifiedBefore, travelerRepository.findById(DAAN).orElseThrow().getModifiedAt());
    }
}
