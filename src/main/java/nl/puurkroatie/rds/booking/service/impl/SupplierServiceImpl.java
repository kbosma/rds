package nl.puurkroatie.rds.booking.service.impl;

import nl.puurkroatie.rds.auth.security.Authorities;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.dto.SupplierDto;
import nl.puurkroatie.rds.booking.entity.Supplier;
import nl.puurkroatie.rds.booking.mapper.SupplierMapper;
import nl.puurkroatie.rds.booking.repository.SupplierRepository;
import nl.puurkroatie.rds.booking.service.AddressCleanup;
import nl.puurkroatie.rds.booking.service.DeletionGuard;
import nl.puurkroatie.rds.booking.service.SupplierService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class SupplierServiceImpl implements SupplierService {

    private final SupplierRepository supplierRepository;
    private final SupplierMapper supplierMapper;

    private final DeletionGuard deletionGuard;
    private final AddressCleanup addressCleanup;

    public SupplierServiceImpl(SupplierRepository supplierRepository, SupplierMapper supplierMapper, DeletionGuard deletionGuard, AddressCleanup addressCleanup) {
        this.supplierRepository = supplierRepository;
        this.supplierMapper = supplierMapper;
        this.deletionGuard = deletionGuard;
        this.addressCleanup = addressCleanup;
    }

    @Override
    public SupplierDto create(SupplierDto dto) {
        String key = requireKey(dto.getKey());
        String telephone = blankToNull(dto.getTelephone());
        Supplier entity = new Supplier(null, key, dto.getName(), telephone)
                .withDetails(key, dto.getName(), telephone, dto.isNonEuro());
        Supplier saved = supplierRepository.save(entity);
        return supplierMapper.toDto(saved);
    }

    @Override
    public SupplierDto update(UUID id, SupplierDto dto) {
        Supplier existing = supplierRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Supplier not found with id: " + id));
        verifyOrganization(existing.getTenantOrganization());
        String key = existing.isListed() ? requireKey(dto.getKey()) : blankToNull(dto.getKey());
        Supplier saved = supplierRepository.save(existing.withDetails(key, dto.getName(),
                blankToNull(dto.getTelephone()), dto.isNonEuro()));
        return supplierMapper.toDto(saved);
    }

    @Override
    public void delete(UUID id) {
        Supplier existing = supplierRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Supplier not found with id: " + id));
        verifyOrganization(existing.getTenantOrganization());
        deletionGuard.verifySupplierDeletable(id);
        List<UUID> addressIds = addressCleanup.ofSupplier(id);
        supplierRepository.deleteById(id);
        addressCleanup.deleteIfUnused(addressIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupplierDto> findAll() {
        if (isAdmin()) {
            return supplierRepository.findByListedTrue().stream()
                    .map(supplierMapper::toDto)
                    .toList();
        }
        return supplierRepository.findByTenantOrganizationAndListedTrue(TenantContext.getOrganizationId()).stream()
                .map(supplierMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SupplierDto> findById(UUID id) {
        return supplierRepository.findById(id)
                .filter(entity -> isAdmin() || entity.getTenantOrganization().equals(TenantContext.getOrganizationId()))
                .map(supplierMapper::toDto);
    }

    @Override
    public SupplierDto addToList(UUID id, String key) {
        Supplier existing = supplierRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Supplier not found with id: " + id));
        verifyOrganization(existing.getTenantOrganization());
        if (existing.isListed()) {
            return supplierMapper.toDto(existing);
        }
        return supplierMapper.toDto(supplierRepository.save(existing.listedAs(requireKey(key))));
    }

    /** Een leverancier in de lijst heeft altijd een code (ook in de database afgedwongen, V3). */
    private static String requireKey(String key) {
        String clean = blankToNull(key);
        if (clean == null) {
            throw new IllegalArgumentException("Een leverancier in de lijst moet een code hebben");
        }
        return clean;
    }

    private boolean isAdmin() {
        return TenantContext.hasAuthority(Authorities.PLATFORM_ADMIN);
    }

    private void verifyOrganization(UUID organizationId) {
        if (!isAdmin() && !organizationId.equals(TenantContext.getOrganizationId())) {
            throw new AccessDeniedException("Access denied: resource belongs to another organization");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
