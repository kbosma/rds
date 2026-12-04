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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Een regel van een inkoopfactuur, gekoppeld aan een inkooppost (§6.2). {@code partial} = een deelfactuur (bijvoorbeeld
 * het voorschot): die wordt niet tegen de afgesproken prijs gecontroleerd; de laatste factuur voor een post wel (§6.5).
 */
@Entity
@Table(name = "purchase_invoice_line")
public class PurchaseInvoiceLine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "purchase_invoice_line_id")
    private UUID purchaseInvoiceLineId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "purchase_invoice_id", nullable = false)
    private PurchaseInvoice purchaseInvoice;

    @Column(name = "sequence", nullable = false)
    private int sequence;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_cost_id")
    private BookingCost bookingCost;

    @Enumerated(EnumType.STRING)
    @Column(name = "matched_by")
    private InvoiceLineMatch matchedBy;

    @Column(name = "description", nullable = false)
    private String description;

    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    @Column(name = "partial", nullable = false)
    private boolean partial;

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

    protected PurchaseInvoiceLine() {
    }

    public PurchaseInvoiceLine(PurchaseInvoice purchaseInvoice, int sequence, BookingCost bookingCost,
                               InvoiceLineMatch matchedBy, String description, BigDecimal amount, boolean partial) {
        this.purchaseInvoice = purchaseInvoice;
        this.sequence = sequence;
        this.bookingCost = bookingCost;
        this.matchedBy = matchedBy;
        this.description = description;
        this.amount = amount;
        this.partial = partial;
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

    public UUID getPurchaseInvoiceLineId() {
        return purchaseInvoiceLineId;
    }

    public PurchaseInvoice getPurchaseInvoice() {
        return purchaseInvoice;
    }

    public int getSequence() {
        return sequence;
    }

    public BookingCost getBookingCost() {
        return bookingCost;
    }

    public InvoiceLineMatch getMatchedBy() {
        return matchedBy;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public boolean isPartial() {
        return partial;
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
