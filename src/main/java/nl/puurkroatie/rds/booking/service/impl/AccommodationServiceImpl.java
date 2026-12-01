package nl.puurkroatie.rds.booking.service.impl;

import nl.puurkroatie.rds.auth.security.Authorities;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.dto.AccommodationDto;
import nl.puurkroatie.rds.booking.dto.AddressDto;
import nl.puurkroatie.rds.booking.dto.UnlistedAccommodationDto;
import nl.puurkroatie.rds.booking.entity.Accommodation;
import nl.puurkroatie.rds.booking.entity.AccommodationAddress;
import nl.puurkroatie.rds.booking.entity.Address;
import nl.puurkroatie.rds.booking.entity.AddressRole;
import nl.puurkroatie.rds.booking.mapper.AccommodationMapper;
import nl.puurkroatie.rds.booking.repository.AccommodationAddressRepository;
import nl.puurkroatie.rds.booking.repository.AccommodationRepository;
import nl.puurkroatie.rds.booking.repository.AddressRepository;
import nl.puurkroatie.rds.booking.service.AddressCleanup;
import nl.puurkroatie.rds.booking.service.DeletionGuard;
import nl.puurkroatie.rds.booking.service.AccommodationService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class AccommodationServiceImpl implements AccommodationService {

    private final AccommodationRepository accommodationRepository;
    private final AccommodationMapper accommodationMapper;

    private final DeletionGuard deletionGuard;
    private final AddressCleanup addressCleanup;
    private final AddressRepository addressRepository;
    private final AccommodationAddressRepository accommodationAddressRepository;

    public AccommodationServiceImpl(AccommodationRepository accommodationRepository, AccommodationMapper accommodationMapper,
                                    DeletionGuard deletionGuard, AddressCleanup addressCleanup,
                                    AddressRepository addressRepository, AccommodationAddressRepository accommodationAddressRepository) {
        this.accommodationRepository = accommodationRepository;
        this.accommodationMapper = accommodationMapper;
        this.deletionGuard = deletionGuard;
        this.addressCleanup = addressCleanup;
        this.addressRepository = addressRepository;
        this.accommodationAddressRepository = accommodationAddressRepository;
    }

    @Override
    public AccommodationDto create(AccommodationDto dto) {
        Accommodation entity = new Accommodation(
                requireKey(dto.getKey()),
                dto.getName()
        );
        Accommodation saved = accommodationRepository.save(entity);
        return accommodationMapper.toDto(saved);
    }

    @Override
    public AccommodationDto update(UUID id, AccommodationDto dto) {
        Accommodation existing = accommodationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Accommodation not found with id: " + id));
        verifyOrganization(existing.getTenantOrganization());
        // In de lijst blijft de code verplicht; of ze in de lijst staat, verandert hier niet.
        String key = existing.isListed() ? requireKey(dto.getKey()) : blankToNull(dto.getKey());
        Accommodation entity = accommodationMapper.toEntity(id, new AccommodationDto(id, key, dto.getName(),
                null, null, null, null, null, existing.isListed()), existing.isListed());
        Accommodation saved = accommodationRepository.save(entity);
        return accommodationMapper.toDto(saved);
    }

    @Override
    public void delete(UUID id) {
        Accommodation existing = accommodationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Accommodation not found with id: " + id));
        verifyOrganization(existing.getTenantOrganization());
        deletionGuard.verifyAccommodationDeletable(id);
        List<UUID> addressIds = addressCleanup.ofAccommodation(id);
        accommodationRepository.deleteById(id);
        addressCleanup.deleteIfUnused(addressIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccommodationDto> findAll() {
        if (isAdmin()) {
            return accommodationRepository.findByListedTrue().stream()
                    .map(accommodationMapper::toDto)
                    .toList();
        }
        return accommodationRepository.findByTenantOrganizationAndListedTrue(TenantContext.getOrganizationId()).stream()
                .map(accommodationMapper::toDto)
                .toList();
    }

    @Override
    public AccommodationDto createUnlisted(UnlistedAccommodationDto dto) {
        Accommodation saved = accommodationRepository.save(Accommodation.unlisted(blankToNull(dto.key()), dto.name().strip()));
        if (dto.addresses() != null) {
            for (AddressDto a : dto.addresses()) {
                Address address = addressRepository.save(new Address(a.getStreet(), a.getHousenumber(), a.getHousenumberAddition(),
                        a.getPostalcode(), a.getCity(), a.getCountry(), AddressRole.fromValue(a.getAddressrole())));
                accommodationAddressRepository.save(new AccommodationAddress(saved, address));
            }
        }
        return accommodationMapper.toDto(saved);
    }

    @Override
    public AccommodationDto addToList(UUID id, String key) {
        Accommodation existing = accommodationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Accommodation not found with id: " + id));
        verifyOrganization(existing.getTenantOrganization());
        if (existing.isListed()) {
            return accommodationMapper.toDto(existing);
        }
        return accommodationMapper.toDto(accommodationRepository.save(existing.listedAs(requireKey(key))));
    }

    /** Een accommodatie in de lijst heeft altijd een code (ook in de database afgedwongen, V30). */
    private static String requireKey(String key) {
        String clean = blankToNull(key);
        if (clean == null) {
            throw new IllegalArgumentException("Een accommodatie in de lijst moet een code hebben");
        }
        return clean;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AccommodationDto> findById(UUID id) {
        return accommodationRepository.findById(id)
                .filter(entity -> isAdmin() || entity.getTenantOrganization().equals(TenantContext.getOrganizationId()))
                .map(accommodationMapper::toDto);
    }

    private boolean isAdmin() {
        return TenantContext.hasAuthority(Authorities.PLATFORM_ADMIN);
    }

    private void verifyOrganization(UUID organizationId) {
        if (!isAdmin() && !organizationId.equals(TenantContext.getOrganizationId())) {
            throw new AccessDeniedException("Access denied: resource belongs to another organization");
        }
    }
}
