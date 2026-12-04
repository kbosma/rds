package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.auth.repository.AccountRoleRepository;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.common.ConflictException;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * Vier ogen (§11.2): RDS telt zelf de actieve gebruikers met het goedkeuringsrecht. Bij twee of meer keurt een ander
 * goed dan wie de handeling klaarzette; bij één persoon mag die het zelf. Er is niets in te stellen.
 */
@Component
public class FourEyes {

    private final AccountRoleRepository accountRoleRepository;
    private final Clock clock;

    public FourEyes(AccountRoleRepository accountRoleRepository, Clock clock) {
        this.accountRoleRepository = accountRoleRepository;
        this.clock = clock;
    }

    /** Of de eigen organisatie meer dan één actieve gebruiker met deze authority heeft. */
    public boolean multipleApprovers(String authority) {
        UUID organizationId = TenantContext.getOrganizationId();
        return organizationId != null && accountRoleRepository.countUsableAccountsWithAuthority(organizationId,
                authority, LocalDateTime.now(clock)) > 1;
    }

    /** Weigert (409) als de ingelogde gebruiker ook degene is die de handeling klaarzette. */
    public void requireOtherPerson(UUID preparedBy, String what) {
        if (Objects.equals(preparedBy, TenantContext.getAccountId())) {
            throw new ConflictException("Vier ogen: " + what + " moet worden goedgekeurd door een ander dan wie het"
                    + " klaarzette");
        }
    }
}
