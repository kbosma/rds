package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.SupplierBankChangeDto;
import nl.puurkroatie.rds.purchase.dto.SupplierBankChangeRequestDto;
import nl.puurkroatie.rds.purchase.dto.SupplierBankDto;

import java.util.List;
import java.util.UUID;

/**
 * Bankgegevens van leveranciers (§11.3). Een IBAN verandert alleen via een wijziging met het vinkje "telefonisch
 * gecontroleerd" en een goedkeuring: bij meerdere goedkeurders door een ander, bij één persoon door die persoon zelf,
 * met 24 uur wachttijd en een mail.
 */
public interface SupplierBankService {

    SupplierBankDto findBySupplier(UUID supplierId);

    SupplierBankDto requestChange(UUID supplierId, SupplierBankChangeRequestDto dto);

    SupplierBankDto approve(UUID changeId);

    SupplierBankDto reject(UUID changeId);

    /** Openstaande wijzigingen in de eigen organisatie, om goed te keuren. */
    List<SupplierBankChangeDto> pending();
}
