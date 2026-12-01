package nl.puurkroatie.rds.booking.service.impl;

import nl.puurkroatie.rds.auth.security.Authorities;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.dto.TravelerDto;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.DietaryRequirement;
import nl.puurkroatie.rds.booking.entity.DietarySource;
import nl.puurkroatie.rds.booking.entity.Gender;
import nl.puurkroatie.rds.booking.entity.Traveler;
import nl.puurkroatie.rds.booking.mapper.TravelerMapper;
import nl.puurkroatie.rds.booking.repository.BookingRepository;
import nl.puurkroatie.rds.booking.repository.TravelerRepository;
import nl.puurkroatie.rds.booking.service.TravelerService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class TravelerServiceImpl implements TravelerService {

    private final TravelerRepository travelerRepository;
    private final BookingRepository bookingRepository;
    private final TravelerMapper travelerMapper;
    private final Clock clock;

    public TravelerServiceImpl(TravelerRepository travelerRepository, BookingRepository bookingRepository, TravelerMapper travelerMapper,
                               Clock clock) {
        this.travelerRepository = travelerRepository;
        this.bookingRepository = bookingRepository;
        this.travelerMapper = travelerMapper;
        this.clock = clock;
    }

    @Override
    public TravelerDto create(TravelerDto dto) {
        Traveler entity = toEntity(dto);
        Traveler saved = travelerRepository.save(entity);
        return travelerMapper.toDto(saved);
    }

    @Override
    public TravelerDto update(UUID id, TravelerDto dto) {
        Traveler existing = travelerRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Traveler not found with id: " + id));
        verifyOrganization(existing.getTenantOrganization());
        Traveler entity = toEntity(id, dto, existing);
        Traveler saved = travelerRepository.save(entity);
        return travelerMapper.toDto(saved);
    }

    @Override
    public void delete(UUID id) {
        Traveler existing = travelerRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Traveler not found with id: " + id));
        verifyOrganization(existing.getTenantOrganization());
        travelerRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TravelerDto> findAll() {
        if (isAdmin()) {
            return travelerRepository.findAll().stream()
                    .map(travelerMapper::toDto)
                    .toList();
        }
        return travelerRepository.findByTenantOrganization(TenantContext.getOrganizationId()).stream()
                .map(travelerMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TravelerDto> findById(UUID id) {
        return travelerRepository.findById(id)
                .filter(entity -> isAdmin() || entity.getTenantOrganization().equals(TenantContext.getOrganizationId()))
                .map(travelerMapper::toDto);
    }

    private boolean isAdmin() {
        return TenantContext.hasAuthority(Authorities.PLATFORM_ADMIN);
    }

    /** De boeking waaraan dit object gekoppeld wordt moet van de eigen organisatie zijn (ADMIN: alle). */
    private Booking resolveBooking(UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found with id: " + bookingId));
        verifyOrganization(booking.getTenantOrganization());
        return booking;
    }

    private void verifyOrganization(UUID organizationId) {
        if (!isAdmin() && !organizationId.equals(TenantContext.getOrganizationId())) {
            throw new AccessDeniedException("Access denied: resource belongs to another organization");
        }
    }

    private Traveler toEntity(TravelerDto dto) {
        Booking booking = resolveBooking(dto.getBookingId());
        Gender gender = dto.getGender() != null ? Gender.fromValue(dto.getGender()) : null;
        Set<DietaryRequirement> requirements = parseRequirements(dto.getDietaryRequirements());
        String notes = normalizeNotes(dto.getDietaryNotes());
        boolean filledIn = !requirements.isEmpty() || notes != null;
        return new Traveler(
                null,
                booking,
                dto.getFirstname(),
                dto.getPrefix(),
                dto.getLastname(),
                gender,
                dto.getBirthdate(),
                dto.getInitials(),
                requirements,
                notes,
                filledIn ? LocalDateTime.now(clock) : null,
                filledIn ? DietarySource.EMPLOYEE : null
        );
    }

    /**
     * Bijgewerkte reiziger. Wanneer en door wie de dieetwensen wijzigden verandert alleen als keuzes of toelichting
     * echt anders zijn; anders blijft de vorige wijziging (bv. door de boeker) zichtbaar.
     */
    private Traveler toEntity(UUID id, TravelerDto dto, Traveler existing) {
        Booking booking = resolveBooking(dto.getBookingId());
        Gender gender = dto.getGender() != null ? Gender.fromValue(dto.getGender()) : null;
        Set<DietaryRequirement> requirements = parseRequirements(dto.getDietaryRequirements());
        String notes = normalizeNotes(dto.getDietaryNotes());
        boolean changed = !requirements.equals(existing.getDietaryRequirements())
                || !Objects.equals(notes, existing.getDietaryNotes());
        return new Traveler(
                id,
                booking,
                dto.getFirstname(),
                dto.getPrefix(),
                dto.getLastname(),
                gender,
                dto.getBirthdate(),
                dto.getInitials(),
                requirements,
                notes,
                changed ? LocalDateTime.now(clock) : existing.getDietaryModifiedAt(),
                changed ? DietarySource.EMPLOYEE : existing.getDietaryModifiedBy()
        ).withCreationOf(existing);
    }

    /** Tekstwaarden naar de vaste lijst; een onbekende waarde geeft een 400 (via EnumValues). */
    private static Set<DietaryRequirement> parseRequirements(List<String> values) {
        Set<DietaryRequirement> result = EnumSet.noneOf(DietaryRequirement.class);
        if (values != null) {
            values.forEach(value -> result.add(DietaryRequirement.fromValue(value)));
        }
        return result;
    }

    /** Lege toelichting = geen toelichting. */
    private static String normalizeNotes(String notes) {
        return notes == null || notes.isBlank() ? null : notes.strip();
    }
}
