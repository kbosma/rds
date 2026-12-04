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

/** Eén regel in het logboek van prijswijzigingen van een inkooppost (§10). Wie en wanneer: de auditvelden. */
@Entity
@Table(name = "booking_cost_price_change")
public class BookingCostPriceChange {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "booking_cost_price_change_id")
    private UUID bookingCostPriceChangeId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_cost_id", nullable = false)
    private BookingCost bookingCost;

    @Column(name = "old_price", nullable = false)
    private BigDecimal oldPrice;

    @Column(name = "new_price", nullable = false)
    private BigDecimal newPrice;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false)
    private PriceChangeReason reason;

    /** Bij reden INVOICE: de factuur waarop de prijs is aangepast. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "purchase_invoice_id")
    private PurchaseInvoice purchaseInvoice;

    @Column(name = "automatic", nullable = false)
    private boolean automatic;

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

    protected BookingCostPriceChange() {
    }

    public BookingCostPriceChange(BookingCost bookingCost, BigDecimal oldPrice, BigDecimal newPrice,
                                  PriceChangeReason reason, boolean automatic) {
        this.bookingCost = bookingCost;
        this.oldPrice = oldPrice;
        this.newPrice = newPrice;
        this.reason = reason;
        this.automatic = automatic;
    }

    /** Een prijswijziging op een factuur (reden INVOICE); {@code automatic} = binnen de tolerantie, door RDS zelf. */
    public static BookingCostPriceChange onInvoice(BookingCost bookingCost, BigDecimal oldPrice, BigDecimal newPrice,
                                                   PurchaseInvoice invoice, boolean automatic) {
        BookingCostPriceChange change = new BookingCostPriceChange(bookingCost, oldPrice, newPrice,
                PriceChangeReason.INVOICE, automatic);
        change.purchaseInvoice = invoice;
        return change;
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

    public UUID getBookingCostPriceChangeId() {
        return bookingCostPriceChangeId;
    }

    public BookingCost getBookingCost() {
        return bookingCost;
    }

    public BigDecimal getOldPrice() {
        return oldPrice;
    }

    public BigDecimal getNewPrice() {
        return newPrice;
    }

    public PriceChangeReason getReason() {
        return reason;
    }

    public PurchaseInvoice getPurchaseInvoice() {
        return purchaseInvoice;
    }

    public boolean isAutomatic() {
        return automatic;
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
