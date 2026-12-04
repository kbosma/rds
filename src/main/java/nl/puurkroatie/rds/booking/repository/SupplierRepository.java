package nl.puurkroatie.rds.booking.repository;

import nl.puurkroatie.rds.booking.entity.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SupplierRepository extends JpaRepository<Supplier, UUID> {

    List<Supplier> findByTenantOrganization(UUID tenantOrganization);

    /** Leveranciers in de lijst (zonder losse leveranciers). */
    List<Supplier> findByTenantOrganizationAndListedTrue(UUID tenantOrganization);

    List<Supplier> findByListedTrue();

    /** Leveranciers met dit IBAN (om een afschrijving te herkennen, §9). */
    List<Supplier> findByTenantOrganizationAndIban(UUID tenantOrganization, String iban);
}
