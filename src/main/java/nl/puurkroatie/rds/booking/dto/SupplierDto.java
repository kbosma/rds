package nl.puurkroatie.rds.booking.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import nl.puurkroatie.rds.common.Default;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.UUID;

public class SupplierDto {

    private UUID supplierId;
    /** Code; verplicht voor een leverancier in de lijst, leeg bij een losse leverancier (de service controleert dat). */
    @Size(max = 255)
    private String key;
    @NotNull
    @Size(max = 255)
    private String name;
    private LocalDateTime createdAt;
    private UUID createdBy;
    private LocalDateTime modifiedAt;
    private UUID modifiedBy;
    private UUID tenantOrganization;
    /** Telefoonnummer (optioneel). */
    @Size(max = 50)
    private String telephone;
    /** {@code false} = losse leverancier (§4.4 voorstel leveranciersbetalingen). Alleen-lezen. */
    private boolean listed = true;
    /** Betaalt niet in euro (§7.6 voorstel leveranciersbetalingen): blijft buiten de betaalrun. */
    private boolean nonEuro;

    @Default
    public SupplierDto(UUID supplierId, String key, String name, LocalDateTime createdAt, UUID createdBy, LocalDateTime modifiedAt, UUID modifiedBy, UUID tenantOrganization, String telephone, boolean listed, boolean nonEuro) {
        this.supplierId = supplierId;
        this.key = key;
        this.name = name;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.modifiedAt = modifiedAt;
        this.modifiedBy = modifiedBy;
        this.tenantOrganization = tenantOrganization;
        this.telephone = telephone;
        this.listed = listed;
        this.nonEuro = nonEuro;
    }

    @JsonCreator
    public SupplierDto(UUID supplierId, String key, String name, LocalDateTime createdAt, UUID createdBy, LocalDateTime modifiedAt, UUID modifiedBy, String telephone, Boolean nonEuro) {
        this.supplierId = supplierId;
        this.key = key;
        this.name = name;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.modifiedAt = modifiedAt;
        this.modifiedBy = modifiedBy;
        this.telephone = telephone;
        this.nonEuro = Boolean.TRUE.equals(nonEuro);
    }

    public UUID getSupplierId() {
        return supplierId;
    }

    public String getKey() {
        return key;
    }

    public String getName() {
        return name;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public LocalDateTime getModifiedAt() {
        return modifiedAt;
    }

    public UUID getModifiedBy() {
        return modifiedBy;
    }

    public UUID getTenantOrganization() {
        return tenantOrganization;
    }

    public String getTelephone() {
        return telephone;
    }

    public boolean isNonEuro() {
        return nonEuro;
    }

    public boolean isListed() {
        return listed;
    }
}
