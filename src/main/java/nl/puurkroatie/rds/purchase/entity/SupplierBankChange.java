package nl.puurkroatie.rds.purchase.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.entity.Supplier;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Een wijziging van het IBAN van een leverancier (§11.3): oud, nieuw, telefonisch gecontroleerd door wie, en de
 * goedkeuring. Het nieuwe IBAN geldt pas na goedkeuring, en bij één goedkeurder pas 24 uur daarna.
 */
@Entity
@Table(name = "supplier_bank_change")
public class SupplierBankChange {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "supplier_bank_change_id")
    private UUID supplierBankChangeId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "old_iban")
    private String oldIban;

    @Column(name = "new_iban", nullable = false)
    private String newIban;

    @Column(name = "old_bic")
    private String oldBic;

    @Column(name = "new_bic")
    private String newBic;

    @Column(name = "old_account_holder")
    private String oldAccountHolder;

    @Column(name = "new_account_holder", nullable = false)
    private String newAccountHolder;

    @Column(name = "phone_verified_by", nullable = false)
    private UUID phoneVerifiedBy;

    @Column(name = "phone_verified_at", nullable = false)
    private LocalDateTime phoneVerifiedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private BankChangeStatus status;

    /** Goedgekeurd of afgewezen door. */
    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "effective_from")
    private LocalDateTime effectiveFrom;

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

    protected SupplierBankChange() {
    }

    /** Een nieuwe wijziging (PENDING) van de huidige bankgegevens van {@code supplier} naar de nieuwe. */
    public SupplierBankChange(Supplier supplier, String newIban, String newBic, String newAccountHolder,
                              UUID phoneVerifiedBy, LocalDateTime phoneVerifiedAt) {
        this.supplier = supplier;
        this.oldIban = supplier.getIban();
        this.oldBic = supplier.getBic();
        this.oldAccountHolder = supplier.getAccountHolderName();
        this.newIban = newIban;
        this.newBic = newBic;
        this.newAccountHolder = newAccountHolder;
        this.phoneVerifiedBy = phoneVerifiedBy;
        this.phoneVerifiedAt = phoneVerifiedAt;
        this.status = BankChangeStatus.PENDING;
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

    public SupplierBankChange approved(UUID accountId, LocalDateTime at, LocalDateTime from) {
        SupplierBankChange copy = copy();
        copy.status = BankChangeStatus.APPROVED;
        copy.approvedBy = accountId;
        copy.approvedAt = at;
        copy.effectiveFrom = from;
        return copy;
    }

    public SupplierBankChange rejected(UUID accountId, LocalDateTime at) {
        SupplierBankChange copy = copy();
        copy.status = BankChangeStatus.REJECTED;
        copy.approvedBy = accountId;
        copy.approvedAt = at;
        return copy;
    }

    private SupplierBankChange copy() {
        SupplierBankChange copy = new SupplierBankChange();
        copy.supplierBankChangeId = supplierBankChangeId;
        copy.supplier = supplier;
        copy.oldIban = oldIban;
        copy.newIban = newIban;
        copy.oldBic = oldBic;
        copy.newBic = newBic;
        copy.oldAccountHolder = oldAccountHolder;
        copy.newAccountHolder = newAccountHolder;
        copy.phoneVerifiedBy = phoneVerifiedBy;
        copy.phoneVerifiedAt = phoneVerifiedAt;
        copy.status = status;
        copy.approvedBy = approvedBy;
        copy.approvedAt = approvedAt;
        copy.effectiveFrom = effectiveFrom;
        copy.createdAt = createdAt;
        copy.createdBy = createdBy;
        copy.modifiedAt = modifiedAt;
        copy.modifiedBy = modifiedBy;
        copy.tenantOrganization = tenantOrganization;
        return copy;
    }

    public UUID getSupplierBankChangeId() {
        return supplierBankChangeId;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public String getOldIban() {
        return oldIban;
    }

    public String getNewIban() {
        return newIban;
    }

    public String getOldBic() {
        return oldBic;
    }

    public String getNewBic() {
        return newBic;
    }

    public String getOldAccountHolder() {
        return oldAccountHolder;
    }

    public String getNewAccountHolder() {
        return newAccountHolder;
    }

    public UUID getPhoneVerifiedBy() {
        return phoneVerifiedBy;
    }

    public LocalDateTime getPhoneVerifiedAt() {
        return phoneVerifiedAt;
    }

    public BankChangeStatus getStatus() {
        return status;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    public LocalDateTime getApprovedAt() {
        return approvedAt;
    }

    public LocalDateTime getEffectiveFrom() {
        return effectiveFrom;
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
