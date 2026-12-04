package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Een betaalrekening van de organisatie (§7.5). */
public record OrganizationBankAccountDto(
        UUID organizationBankAccountId,
        @NotBlank @Size(max = 42) String iban,
        @Size(max = 11) String bic,
        @NotBlank @Size(max = 70) String accountHolder,
        Boolean isDefault) {

    /** Of dit de standaardrekening moet worden; ontbreekt het, dan niet. */
    public boolean makeDefault() {
        return Boolean.TRUE.equals(isDefault);
    }
}
