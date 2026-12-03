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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Termijn: wat we op een datum aan de leverancier moeten betalen (§5.3, §5.4). Een verwachting, geen betaling: betaald
 * volgt uit de allocaties van betalingen en wordt niet opgeslagen.
 */
@Entity
@Table(name = "booking_cost_installment")
public class BookingCostInstallment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "booking_cost_installment_id")
    private UUID bookingCostInstallmentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_cost_id", nullable = false)
    private BookingCost bookingCost;

    @Column(name = "sequence", nullable = false)
    private int sequence;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false)
    private InstallmentKind kind;

    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "awaiting_invoice", nullable = false)
    private boolean awaitingInvoice;

    @Column(name = "invoice_offset_days")
    private Integer invoiceOffsetDays;

    @Column(name = "released_at")
    private LocalDateTime releasedAt;

    @Column(name = "released_by")
    private UUID releasedBy;

    @Column(name = "cancelled", nullable = false)
    private boolean cancelled;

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

    protected BookingCostInstallment() {
    }

    public BookingCostInstallment(BookingCost bookingCost, int sequence, InstallmentKind kind, BigDecimal amount,
                                  LocalDate dueDate, boolean awaitingInvoice, Integer invoiceOffsetDays) {
        this.bookingCost = bookingCost;
        this.sequence = sequence;
        this.kind = kind;
        this.amount = amount;
        this.dueDate = dueDate;
        this.awaitingInvoice = awaitingInvoice;
        this.invoiceOffsetDays = invoiceOffsetDays;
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

    /** Dit termijn met een ander bedrag. */
    public BookingCostInstallment withAmount(BigDecimal newAmount) {
        BookingCostInstallment copy = copy();
        copy.amount = newAmount;
        return copy;
    }

    /** Dit termijn met een vaste vervaldatum: wacht daarna niet meer op een factuur. */
    public BookingCostInstallment withDueDate(LocalDate newDueDate) {
        BookingCostInstallment copy = copy();
        copy.dueDate = newDueDate;
        copy.awaitingInvoice = false;
        return copy;
    }

    /** Dit termijn, handmatig vrijgegeven om te betalen. */
    public BookingCostInstallment released(LocalDateTime at, UUID accountId) {
        BookingCostInstallment copy = copy();
        copy.releasedAt = at;
        copy.releasedBy = accountId;
        return copy;
    }

    private BookingCostInstallment copy() {
        BookingCostInstallment copy = new BookingCostInstallment(bookingCost, sequence, kind, amount, dueDate,
                awaitingInvoice, invoiceOffsetDays);
        copy.bookingCostInstallmentId = bookingCostInstallmentId;
        copy.releasedAt = releasedAt;
        copy.releasedBy = releasedBy;
        copy.cancelled = cancelled;
        copy.createdAt = createdAt;
        copy.createdBy = createdBy;
        copy.modifiedAt = modifiedAt;
        copy.modifiedBy = modifiedBy;
        copy.tenantOrganization = tenantOrganization;
        return copy;
    }

    public UUID getBookingCostInstallmentId() {
        return bookingCostInstallmentId;
    }

    public BookingCost getBookingCost() {
        return bookingCost;
    }

    public int getSequence() {
        return sequence;
    }

    public InstallmentKind getKind() {
        return kind;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public boolean isAwaitingInvoice() {
        return awaitingInvoice;
    }

    public Integer getInvoiceOffsetDays() {
        return invoiceOffsetDays;
    }

    public LocalDateTime getReleasedAt() {
        return releasedAt;
    }

    public UUID getReleasedBy() {
        return releasedBy;
    }

    public boolean isCancelled() {
        return cancelled;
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
