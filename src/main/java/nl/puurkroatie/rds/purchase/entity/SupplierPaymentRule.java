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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Eén regel van het betaalschema van een leverancier (§5.1), bijvoorbeeld "30% — 14 dagen na bevestiging". */
@Entity
@Table(name = "supplier_payment_rule")
public class SupplierPaymentRule {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "supplier_payment_rule_id")
    private UUID supplierPaymentRuleId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "sequence", nullable = false)
    private int sequence;

    /** Percentage van de inkoopprijs; {@code null} is "de rest" (alleen de laatste regel). */
    @Column(name = "percentage")
    private BigDecimal percentage;

    @Enumerated(EnumType.STRING)
    @Column(name = "anchor", nullable = false)
    private PaymentAnchor anchor;

    /** Dagen na (positief) of vóór (negatief) het anker. */
    @Column(name = "offset_days", nullable = false)
    private int offsetDays;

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

    protected SupplierPaymentRule() {
    }

    public SupplierPaymentRule(Supplier supplier, int sequence, BigDecimal percentage, PaymentAnchor anchor, int offsetDays) {
        this.supplier = supplier;
        this.sequence = sequence;
        this.percentage = percentage;
        this.anchor = anchor;
        this.offsetDays = offsetDays;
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

    public UUID getSupplierPaymentRuleId() {
        return supplierPaymentRuleId;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public int getSequence() {
        return sequence;
    }

    public BigDecimal getPercentage() {
        return percentage;
    }

    public PaymentAnchor getAnchor() {
        return anchor;
    }

    public int getOffsetDays() {
        return offsetDays;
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
