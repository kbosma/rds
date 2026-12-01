package nl.puurkroatie.rds.booking.service;

import nl.puurkroatie.rds.booking.dto.AccommodationDto;
import nl.puurkroatie.rds.booking.dto.UnlistedAccommodationDto;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccommodationService {

    AccommodationDto create(AccommodationDto dto);

    AccommodationDto update(UUID id, AccommodationDto dto);

    void delete(UUID id);

    /** De lijst Accommodaties (zonder losse accommodaties). */
    List<AccommodationDto> findAll();

    /** Een losse accommodatie voor één boeking, met haar adressen; staat niet in de lijst. */
    AccommodationDto createUnlisted(UnlistedAccommodationDto dto);

    /** Een losse accommodatie opnemen in de lijst, met een (verplichte) code. */
    AccommodationDto addToList(UUID id, String key);

    Optional<AccommodationDto> findById(UUID id);
}
