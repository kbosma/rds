package nl.puurkroatie.rds.purchase.dto;

import nl.puurkroatie.rds.purchase.entity.BankChangeStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/** Een IBAN-wijziging (§11.3): oud, nieuw, telefonisch gecontroleerd door wie, en de goedkeuring. */
public record SupplierBankChangeDto(
        UUID supplierBankChangeId,
        UUID supplierId,
        String supplierName,
        String oldIban,
        String newIban,
        String oldBic,
        String newBic,
        String oldAccountHolder,
        String newAccountHolder,
        UUID phoneVerifiedBy,
        LocalDateTime phoneVerifiedAt,
        BankChangeStatus status,
        UUID approvedBy,
        LocalDateTime approvedAt,
        LocalDateTime effectiveFrom) {
}
