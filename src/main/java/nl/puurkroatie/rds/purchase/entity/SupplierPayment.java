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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Eén betaling aan een leverancier: een overboeking of een directe aankoop (§14). In fase 1 alleen handmatig vastgelegd
 * (status PAID), met optioneel een bewijs (bon, orderbevestiging, afschrift). Welk deel bij welk termijn hoort, staat in
 * {@link SupplierPaymentAllocation}.
 */
@Entity
@Table(name = "supplier_payment")
public class SupplierPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "supplier_payment_id")
    private UUID supplierPaymentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false)
    private SupplierPaymentMethod paymentMethod;

    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    @Column(name = "payment_date")
    private LocalDate paymentDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private SupplierPaymentStatus status;

    @Column(name = "note")
    private String note;

    @Column(name = "receipt_file", columnDefinition = "bytea")
    private byte[] receiptFile;

    @Column(name = "receipt_file_name")
    private String receiptFileName;

    @Column(name = "receipt_content_type")
    private String receiptContentType;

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

    protected SupplierPayment() {
    }

    /** Een betaling die al gedaan is en nu handmatig wordt vastgelegd. */
    public static SupplierPayment paid(Supplier supplier, SupplierPaymentMethod method, BigDecimal amount,
                                       LocalDate paymentDate, String note) {
        SupplierPayment payment = new SupplierPayment();
        payment.supplier = supplier;
        payment.paymentMethod = method;
        payment.amount = amount;
        payment.paymentDate = paymentDate;
        payment.status = SupplierPaymentStatus.PAID;
        payment.note = note;
        return payment;
    }

    /** Deze betaling met een (nieuw) bewijs. */
    public SupplierPayment withReceipt(byte[] file, String fileName, String contentType) {
        SupplierPayment copy = paid(supplier, paymentMethod, amount, paymentDate, note);
        copy.status = status;
        copy.supplierPaymentId = supplierPaymentId;
        copy.receiptFile = file;
        copy.receiptFileName = fileName;
        copy.receiptContentType = contentType;
        copy.createdAt = createdAt;
        copy.createdBy = createdBy;
        copy.modifiedAt = modifiedAt;
        copy.modifiedBy = modifiedBy;
        copy.tenantOrganization = tenantOrganization;
        return copy;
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

    public boolean hasReceipt() {
        return receiptFileName != null;
    }

    public UUID getSupplierPaymentId() {
        return supplierPaymentId;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public SupplierPaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getPaymentDate() {
        return paymentDate;
    }

    public SupplierPaymentStatus getStatus() {
        return status;
    }

    public String getNote() {
        return note;
    }

    public byte[] getReceiptFile() {
        return receiptFile;
    }

    public String getReceiptFileName() {
        return receiptFileName;
    }

    public String getReceiptContentType() {
        return receiptContentType;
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
