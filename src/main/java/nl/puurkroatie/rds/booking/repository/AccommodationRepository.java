package nl.puurkroatie.rds.booking.repository;

import nl.puurkroatie.rds.booking.entity.Accommodation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AccommodationRepository extends JpaRepository<Accommodation, UUID> {

    List<Accommodation> findByTenantOrganization(UUID tenantOrganization);

    /** De lijst Accommodaties: zonder de losse accommodaties van afzonderlijke boekingen. */
    List<Accommodation> findByTenantOrganizationAndListedTrue(UUID tenantOrganization);

    List<Accommodation> findByListedTrue();
}
