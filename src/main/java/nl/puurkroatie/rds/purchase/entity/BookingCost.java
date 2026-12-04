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
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.BookingActivity;
import nl.puurkroatie.rds.booking.entity.BookingLine;
import nl.puurkroatie.rds.booking.entity.Supplier;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Inkooppost: één ding dat we inkopen (docs/voorstel-leveranciersbetalingen.md, §4). Hangt aan een boeking en eventueel
 * aan een boekingsregel of een boekingsactiviteit; zonder boeking zijn het algemene kosten. Bedragen inclusief btw.
 *
 * Onveranderlijk: elke wijziging levert een nieuwe instantie met hetzelfde id en dezelfde aanmaakgegevens.
 */
@Entity
@Table(name = "booking_cost")
public class BookingCost {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "booking_cost_id")
    private UUID bookingCostId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id")
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_line_id")
    private BookingLine bookingLine;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_activity_id")
    private BookingActivity bookingActivity;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    @Column(name = "description", nullable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "purchase_method", nullable = false)
    private PurchaseMethod purchaseMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false)
    private CostCategory category;

    @Column(name = "purchase_price", nullable = false)
    private BigDecimal purchasePrice;

    @Enumerated(EnumType.STRING)
    @Column(name = "price_status", nullable = false)
    private PriceStatus priceStatus;

    @Column(name = "supplier_reference")
    private String supplierReference;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @Column(name = "confirmed_by")
    private UUID confirmedBy;

    @Column(name = "default_schedule_used", nullable = false)
    private boolean defaultScheduleUsed;

    @Column(name = "coverage_acknowledged_at")
    private LocalDateTime coverageAcknowledgedAt;

    @Column(name = "coverage_acknowledged_by")
    private UUID coverageAcknowledgedBy;

    @Column(name = "created_from_invoice", nullable = false)
    private boolean createdFromInvoice;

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

    protected BookingCost() {
    }

    /** Een nieuwe inkooppost met prijsstatus {@code priceStatus}; nog niet bevestigd. */
    public BookingCost(Booking booking, BookingLine bookingLine, BookingActivity bookingActivity, Supplier supplier,
                       String description, PurchaseMethod purchaseMethod, CostCategory category,
                       BigDecimal purchasePrice, PriceStatus priceStatus, String supplierReference) {
        this.booking = booking;
        this.bookingLine = bookingLine;
        this.bookingActivity = bookingActivity;
        this.supplier = supplier;
        this.description = description;
        this.purchaseMethod = purchaseMethod;
        this.category = category;
        this.purchasePrice = purchasePrice;
        this.priceStatus = priceStatus;
        this.supplierReference = supplierReference;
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

    /** Deze inkooppost met gewijzigde omschrijving, soort, leverancier, referentie en inkoopprijs. */
    public BookingCost withDetails(Supplier newSupplier, String newDescription, CostCategory newCategory,
                                   String newSupplierReference, BigDecimal newPurchasePrice) {
        BookingCost copy = copy();
        copy.supplier = newSupplier;
        copy.description = newDescription;
        copy.category = newCategory;
        copy.supplierReference = newSupplierReference;
        copy.purchasePrice = newPurchasePrice;
        return copy;
    }

    /**
     * Deze inkooppost, bevestigd door {@code accountId}.
     *
     * @param defaultSchedule        of de vaste regel is gebruikt omdat de leverancier geen eigen betaalschema heeft
     * @param coverageAcknowledged   of de medewerker de waarschuwing over de dekking heeft gezien en toch doorging
     */
    public BookingCost confirmed(LocalDateTime at, UUID accountId, boolean defaultSchedule, boolean coverageAcknowledged) {
        BookingCost copy = copy();
        copy.priceStatus = PriceStatus.CONFIRMED;
        copy.confirmedAt = at;
        copy.confirmedBy = accountId;
        copy.defaultScheduleUsed = defaultSchedule;
        if (coverageAcknowledged) {
            copy.coverageAcknowledgedAt = at;
            copy.coverageAcknowledgedBy = accountId;
        }
        return copy;
    }

    /** Deze inkooppost met een andere inkoopprijs (bijvoorbeeld aangepast op een factuur, §6.5). */
    public BookingCost withPurchasePrice(BigDecimal newPurchasePrice) {
        BookingCost copy = copy();
        copy.purchasePrice = newPurchasePrice;
        return copy;
    }

    /** Deze (nieuwe) inkooppost met het kenmerk "ontstaan uit factuur" (§6.6). */
    public BookingCost fromInvoice() {
        BookingCost copy = copy();
        copy.createdFromInvoice = true;
        return copy;
    }

    public boolean isConfirmed() {
        return priceStatus == PriceStatus.CONFIRMED;
    }

    private BookingCost copy() {
        BookingCost copy = new BookingCost(booking, bookingLine, bookingActivity, supplier, description, purchaseMethod,
                category, purchasePrice, priceStatus, supplierReference);
        copy.bookingCostId = bookingCostId;
        copy.confirmedAt = confirmedAt;
        copy.confirmedBy = confirmedBy;
        copy.defaultScheduleUsed = defaultScheduleUsed;
        copy.coverageAcknowledgedAt = coverageAcknowledgedAt;
        copy.coverageAcknowledgedBy = coverageAcknowledgedBy;
        copy.createdFromInvoice = createdFromInvoice;
        copy.createdAt = createdAt;
        copy.createdBy = createdBy;
        copy.modifiedAt = modifiedAt;
        copy.modifiedBy = modifiedBy;
        copy.tenantOrganization = tenantOrganization;
        return copy;
    }

    public UUID getBookingCostId() {
        return bookingCostId;
    }

    public Booking getBooking() {
        return booking;
    }

    public BookingLine getBookingLine() {
        return bookingLine;
    }

    public BookingActivity getBookingActivity() {
        return bookingActivity;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public String getDescription() {
        return description;
    }

    public PurchaseMethod getPurchaseMethod() {
        return purchaseMethod;
    }

    public CostCategory getCategory() {
        return category;
    }

    public BigDecimal getPurchasePrice() {
        return purchasePrice;
    }

    public PriceStatus getPriceStatus() {
        return priceStatus;
    }

    public String getSupplierReference() {
        return supplierReference;
    }

    public LocalDateTime getConfirmedAt() {
        return confirmedAt;
    }

    public UUID getConfirmedBy() {
        return confirmedBy;
    }

    public boolean isDefaultScheduleUsed() {
        return defaultScheduleUsed;
    }

    public LocalDateTime getCoverageAcknowledgedAt() {
        return coverageAcknowledgedAt;
    }

    public UUID getCoverageAcknowledgedBy() {
        return coverageAcknowledgedBy;
    }

    public boolean isCreatedFromInvoice() {
        return createdFromInvoice;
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
