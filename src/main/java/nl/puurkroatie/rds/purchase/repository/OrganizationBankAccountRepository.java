package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.OrganizationBankAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OrganizationBankAccountRepository extends JpaRepository<OrganizationBankAccount, UUID> {

    List<OrganizationBankAccount> findByTenantOrganizationOrderByIsDefaultDescIbanAsc(UUID tenantOrganization);

    boolean existsByTenantOrganizationAndIban(UUID tenantOrganization, String iban);
}
