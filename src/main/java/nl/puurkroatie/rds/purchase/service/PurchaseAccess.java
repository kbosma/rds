package nl.puurkroatie.rds.purchase.service;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.auth.security.Authorities;
import nl.puurkroatie.rds.auth.security.TenantContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Tenant-controle voor de inkoop: een medewerker ziet en wijzigt alleen gegevens van de eigen organisatie; een
 * platformbeheerder over organisaties heen. Lezen van iets van een andere organisatie geeft 404 (het bestaat voor jou
 * niet), wijzigen 403 — zoals elders in het reisdossier.
 */
@Component
public class PurchaseAccess {

    public boolean isAdmin() {
        return TenantContext.hasAuthority(Authorities.PLATFORM_ADMIN);
    }

    public boolean isVisible(UUID organizationId) {
        return isAdmin() || organizationId.equals(TenantContext.getOrganizationId());
    }

    /** Voor lezen: 404 als het bij een andere organisatie hoort. */
    public void verifyVisible(UUID organizationId, String what, UUID id) {
        if (!isVisible(organizationId)) {
            throw new EntityNotFoundException(what + " not found with id: " + id);
        }
    }

    /** Voor wijzigen: 403 als het bij een andere organisatie hoort. */
    public void verifyOrganization(UUID organizationId) {
        if (!isVisible(organizationId)) {
            throw new AccessDeniedException("Access denied: resource belongs to another organization");
        }
    }
}
