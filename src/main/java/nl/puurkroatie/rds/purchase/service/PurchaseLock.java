package nl.puurkroatie.rds.purchase.service;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Eén slot per organisatie voor alles wat bepaalt wat er nog te betalen is: een betaalrun maken of wijzigen, een
 * afschrift inlezen, koppelen, een betaling vastleggen en een export maken. Zo kunnen twee gelijktijdige verzoeken
 * hetzelfde termijn niet allebei toewijzen. Het slot geldt tot het einde van de transactie.
 *
 * <p>{@code FOR NO KEY UPDATE} op de rij van de organisatie: andere gebruikers kunnen gewoon blijven invoeren
 * (verwijzingen naar de organisatie nemen alleen een {@code KEY SHARE}-slot), alleen een tweede slot wacht.
 */
@Component
public class PurchaseLock {

    private final EntityManager entityManager;

    public PurchaseLock(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(UUID organizationId) {
        if (organizationId == null) {
            throw new IllegalStateException("Geen organisatie om op te wachten");
        }
        entityManager.createNativeQuery(
                        "SELECT organization_id FROM organization WHERE organization_id = :id FOR NO KEY UPDATE")
                .setParameter("id", organizationId)
                .getResultList();
    }
}
