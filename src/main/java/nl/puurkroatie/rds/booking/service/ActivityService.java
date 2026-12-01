package nl.puurkroatie.rds.booking.service;

import nl.puurkroatie.rds.booking.dto.ActivityDto;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ActivityService {

    ActivityDto create(ActivityDto dto);

    ActivityDto update(UUID id, ActivityDto dto);

    void delete(UUID id);

    /** De lijst Activiteiten (zonder losse activiteiten). */
    List<ActivityDto> findAll();

    /** Een losse activiteit voor één boeking (naam, omschrijving, type); staat niet in de lijst. */
    ActivityDto createUnlisted(ActivityDto dto);

    /** Een losse activiteit opnemen in de lijst. */
    ActivityDto addToList(UUID id);

    Optional<ActivityDto> findById(UUID id);
}
