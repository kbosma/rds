package nl.puurkroatie.rds.purchase.service.impl;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.common.ConflictException;
import nl.puurkroatie.rds.common.DeletionBlockedException;
import nl.puurkroatie.rds.purchase.dto.OrganizationBankAccountDto;
import nl.puurkroatie.rds.purchase.entity.OrganizationBankAccount;
import nl.puurkroatie.rds.purchase.repository.OrganizationBankAccountRepository;
import nl.puurkroatie.rds.purchase.repository.PaymentBatchRepository;
import nl.puurkroatie.rds.purchase.sepa.Iban;
import nl.puurkroatie.rds.purchase.service.OrganizationBankAccountService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class OrganizationBankAccountServiceImpl implements OrganizationBankAccountService {

    private final OrganizationBankAccountRepository repository;
    private final PaymentBatchRepository batchRepository;

    public OrganizationBankAccountServiceImpl(OrganizationBankAccountRepository repository,
                                              PaymentBatchRepository batchRepository) {
        this.repository = repository;
        this.batchRepository = batchRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrganizationBankAccountDto> findMine() {
        return repository.findByTenantOrganizationOrderByIsDefaultDescIbanAsc(ownOrganization()).stream()
                .map(OrganizationBankAccountServiceImpl::toDto)
                .toList();
    }

    @Override
    public OrganizationBankAccountDto create(OrganizationBankAccountDto dto) {
        UUID organizationId = ownOrganization();
        String iban = Iban.require(dto.iban());
        if (repository.existsByTenantOrganizationAndIban(organizationId, iban)) {
            throw new ConflictException("Deze rekening is al vastgelegd");
        }
        List<OrganizationBankAccount> existing = repository.findByTenantOrganizationOrderByIsDefaultDescIbanAsc(organizationId);
        boolean makeDefault = dto.makeDefault() || existing.isEmpty();
        if (makeDefault) {
            clearDefault(existing, null);
        }
        return toDto(repository.save(new OrganizationBankAccount(iban, Iban.optionalBic(dto.bic()),
                dto.accountHolder().strip(), makeDefault)));
    }

    @Override
    public OrganizationBankAccountDto update(UUID id, OrganizationBankAccountDto dto) {
        OrganizationBankAccount account = ownAccount(id);
        String iban = Iban.require(dto.iban());
        if (!iban.equals(account.getIban())
                && repository.existsByTenantOrganizationAndIban(account.getTenantOrganization(), iban)) {
            throw new ConflictException("Deze rekening is al vastgelegd");
        }
        List<OrganizationBankAccount> all = repository.findByTenantOrganizationOrderByIsDefaultDescIbanAsc(account.getTenantOrganization());
        // Er is altijd een standaard: de standaard uitzetten kan alleen door een andere aan te zetten.
        boolean makeDefault = dto.makeDefault() || account.isDefault();
        if (makeDefault) {
            clearDefault(all, id);
        }
        return toDto(repository.save(account.withDetails(iban, Iban.optionalBic(dto.bic()), dto.accountHolder().strip(),
                makeDefault)));
    }

    @Override
    public void delete(UUID id) {
        OrganizationBankAccount account = ownAccount(id);
        if (batchRepository.existsByBankAccountOrganizationBankAccountId(id)) {
            throw new DeletionBlockedException("This bank account cannot be deleted: payment runs have been made from it.");
        }
        repository.delete(account);
        repository.flush();
        if (account.isDefault()) {
            repository.findByTenantOrganizationOrderByIsDefaultDescIbanAsc(account.getTenantOrganization()).stream()
                    .findFirst()
                    .ifPresent(next -> repository.save(next.withDefault(true)));
        }
    }

    private void clearDefault(List<OrganizationBankAccount> accounts, UUID except) {
        accounts.stream()
                .filter(a -> a.isDefault() && !a.getOrganizationBankAccountId().equals(except))
                .forEach(a -> repository.saveAndFlush(a.withDefault(false)));
    }

    private OrganizationBankAccount ownAccount(UUID id) {
        OrganizationBankAccount account = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Bank account not found with id: " + id));
        if (!account.getTenantOrganization().equals(ownOrganization())) {
            throw new AccessDeniedException("Access denied: resource belongs to another organization");
        }
        return account;
    }

    private static UUID ownOrganization() {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new IllegalStateException("Geen organisatie bekend voor de ingelogde gebruiker");
        }
        return organizationId;
    }

    private static OrganizationBankAccountDto toDto(OrganizationBankAccount a) {
        return new OrganizationBankAccountDto(a.getOrganizationBankAccountId(), a.getIban(), a.getBic(),
                a.getAccountHolder(), a.isDefault());
    }
}
