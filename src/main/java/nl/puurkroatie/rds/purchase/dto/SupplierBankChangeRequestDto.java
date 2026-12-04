package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Een nieuw IBAN voor een leverancier. {@code phoneVerified} is verplicht: telefonisch gecontroleerd bij de leverancier,
 * op het telefoonnummer dat al bekend was (§11.3).
 */
public record SupplierBankChangeRequestDto(
        @NotBlank @Size(max = 42) String iban,
        @Size(max = 11) String bic,
        @NotBlank @Size(max = 70) String accountHolderName,
        boolean phoneVerified) {
}
