package nl.puurkroatie.rds.booking.service;

import nl.puurkroatie.rds.booking.entity.Traveler;
import nl.puurkroatie.rds.booking.repository.TravelerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Bewaartermijn van dieetwensen (gezondheidsgegevens, AVG art. 9): {@value #RETENTION_DAYS} dagen na het einde van
 * de reis worden keuzes, toelichting en "wie/wanneer gewijzigd" gewist. De reiziger zelf blijft bestaan. Zie
 * docs/voorstel-dieten-intoleranties.md §7.
 */
@Service
@Transactional
public class DietaryRetentionService {

    public static final int RETENTION_DAYS = 30;

    private final TravelerRepository travelerRepository;
    private final Clock clock;

    public DietaryRetentionService(TravelerRepository travelerRepository, Clock clock) {
        this.travelerRepository = travelerRepository;
        this.clock = clock;
    }

    /**
     * Wist de dieetwensen van reizigers wier reis meer dan {@value #RETENTION_DAYS} dagen geleden eindigde (eindigde
     * de reis op dag D, dan blijven ze t/m D + 30 staan en zijn ze op D + 31 weg).
     *
     * @return het aantal reizigers waarvan iets gewist is
     */
    public int purgeExpired() {
        LocalDate endedBefore = LocalDate.now(clock).minusDays(RETENTION_DAYS);
        List<Traveler> expired = travelerRepository.findWithDietaryOfTripsEndedBefore(endedBefore);
        expired.forEach(t -> travelerRepository.save(t.withDietary(Set.of(), null, null, null)));
        return expired.size();
    }
}
