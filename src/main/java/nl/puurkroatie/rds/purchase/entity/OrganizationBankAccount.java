package nl.puurkroatie.rds.purchase.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import nl.puurkroatie.rds.auth.security.TenantContext;

import java.time.LocalDateTime;
import java.util.UUID;

/** Een betaalrekening van de organisatie: hiervan betaalt een betaalrun (§7.5). Eén is de standaard. */
@Entity
@Table(name = "organization_bank_account")
public class OrganizationBankAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "organization_bank_account_id")
    private UUID organizationBankAccountId;

    @Column(name = "iban", nullable = false)
    private String iban;

    @Column(name = "bic")
    private String bic;

    @Column(name = "account_holder", nullable = false)
    private String accountHolder;

    @Column(name = "is_default", nullable = false)
    private boolean isDefault;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Column(name = "modified_at")
    private LocalDateTime modifiedAt;

    @Column(name = "modified_by")
    private UUID modifiedBy;

    @Column(name = "tenant_organization", nullable = false, updatable = false)
    private UUID tenantOrganization;

    protected OrganizationBankAccount() {
    }

    public OrganizationBankAccount(String iban, String bic, String accountHolder, boolean isDefault) {
        this.iban = iban;
        this.bic = bic;
        this.accountHolder = accountHolder;
        this.isDefault = isDefault;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.createdBy = TenantContext.getAccountId();
        this.tenantOrganization = TenantContext.getOrganizationId();
    }

    @PreUpdate
    protected void onUpdate() {
        this.modifiedAt = LocalDateTime.now();
        this.modifiedBy = TenantContext.getAccountId();
    }

    public OrganizationBankAccount withDetails(String newIban, String newBic, String newAccountHolder, boolean newDefault) {
        OrganizationBankAccount copy = copy();
        copy.iban = newIban;
        copy.bic = newBic;
        copy.accountHolder = newAccountHolder;
        copy.isDefault = newDefault;
        return copy;
    }

    public OrganizationBankAccount withDefault(boolean newDefault) {
        OrganizationBankAccount copy = copy();
        copy.isDefault = newDefault;
        return copy;
    }

    private OrganizationBankAccount copy() {
        OrganizationBankAccount copy = new OrganizationBankAccount();
        copy.organizationBankAccountId = organizationBankAccountId;
        copy.iban = iban;
        copy.bic = bic;
        copy.accountHolder = accountHolder;
        copy.isDefault = isDefault;
        copy.createdAt = createdAt;
        copy.createdBy = createdBy;
        copy.modifiedAt = modifiedAt;
        copy.modifiedBy = modifiedBy;
        copy.tenantOrganization = tenantOrganization;
        return copy;
    }

    public UUID getOrganizationBankAccountId() {
        return organizationBankAccountId;
    }

    public String getIban() {
        return iban;
    }

    public String getBic() {
        return bic;
    }

    public String getAccountHolder() {
        return accountHolder;
    }

    public boolean isDefault() {
        return isDefault;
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
}
