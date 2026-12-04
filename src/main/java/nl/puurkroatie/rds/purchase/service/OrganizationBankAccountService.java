package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.OrganizationBankAccountDto;

import java.util.List;
import java.util.UUID;

/** De betaalrekening(en) van de eigen organisatie (§7.5): hiervan betaalt een betaalrun. Eén is de standaard. */
public interface OrganizationBankAccountService {

    List<OrganizationBankAccountDto> findMine();

    OrganizationBankAccountDto create(OrganizationBankAccountDto dto);

    OrganizationBankAccountDto update(UUID id, OrganizationBankAccountDto dto);

    void delete(UUID id);
}
