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
 * Een inkoopfactuur of creditnota (negatief totaal) van een leverancier (§6.1). De factuur is de controle: de regels
 * ({@link PurchaseInvoiceLine}) worden gekoppeld aan inkoopposten en tegen de afspraak gecontroleerd. Alle bedragen zijn
 * inclusief btw (§12.5).
 */
@Entity
@Table(name = "purchase_invoice")
public class PurchaseInvoice {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "purchase_invoice_id")
    private UUID purchaseInvoiceId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "invoice_number", nullable = false)
    private String invoiceNumber;

    @Column(name = "invoice_date", nullable = false)
    private LocalDate invoiceDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "total_amount", nullable = false)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private PurchaseInvoiceStatus status;

    @Column(name = "file", columnDefinition = "bytea")
    private byte[] file;

    @Column(name = "file_name")
    private String fileName;

    @Column(name = "file_content_type")
    private String fileContentType;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "submitted_by")
    private UUID submittedBy;

    /** Goedgekeurd of afgekeurd: wanneer en door wie. */
    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "rejection_reason")
    private String rejectionReason;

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

    protected PurchaseInvoice() {
    }

    /** Een nieuw ingevoerde factuur (status RECEIVED). */
    public PurchaseInvoice(Supplier supplier, String invoiceNumber, LocalDate invoiceDate, LocalDate dueDate,
                           BigDecimal totalAmount) {
        this.supplier = supplier;
        this.invoiceNumber = invoiceNumber;
        this.invoiceDate = invoiceDate;
        this.dueDate = dueDate;
        this.totalAmount = totalAmount;
        this.status = PurchaseInvoiceStatus.RECEIVED;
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

    /** Deze factuur met een gewijzigde kop; weer in invoer (RECEIVED), een eerdere afkeuring vervalt. */
    public PurchaseInvoice withHeader(Supplier newSupplier, String newInvoiceNumber, LocalDate newInvoiceDate,
                                      LocalDate newDueDate, BigDecimal newTotalAmount) {
        PurchaseInvoice copy = reopened();
        copy.supplier = newSupplier;
        copy.invoiceNumber = newInvoiceNumber;
        copy.invoiceDate = newInvoiceDate;
        copy.dueDate = newDueDate;
        copy.totalAmount = newTotalAmount;
        return copy;
    }

    /** Deze factuur met het (nieuwe) bestand. */
    public PurchaseInvoice withFile(byte[] newFile, String newFileName, String newContentType) {
        PurchaseInvoice copy = copy();
        copy.file = newFile;
        copy.fileName = newFileName;
        copy.fileContentType = newContentType;
        return copy;
    }

    /** Klaar voor goedkeuring. */
    public PurchaseInvoice submitted(LocalDateTime at, UUID accountId) {
        PurchaseInvoice copy = copy();
        copy.status = PurchaseInvoiceStatus.READY;
        copy.submittedAt = at;
        copy.submittedBy = accountId;
        return copy;
    }

    public PurchaseInvoice approved(LocalDateTime at, UUID accountId) {
        PurchaseInvoice copy = copy();
        copy.status = PurchaseInvoiceStatus.APPROVED;
        copy.approvedAt = at;
        copy.approvedBy = accountId;
        copy.rejectionReason = null;
        return copy;
    }

    public PurchaseInvoice rejected(LocalDateTime at, UUID accountId, String reason) {
        PurchaseInvoice copy = copy();
        copy.status = PurchaseInvoiceStatus.REJECTED;
        copy.approvedAt = at;
        copy.approvedBy = accountId;
        copy.rejectionReason = reason;
        return copy;
    }

    /** Terug in invoer: klaarzetten, goed- of afkeuren vervalt. */
    private PurchaseInvoice reopened() {
        PurchaseInvoice copy = copy();
        copy.status = PurchaseInvoiceStatus.RECEIVED;
        copy.submittedAt = null;
        copy.submittedBy = null;
        copy.approvedAt = null;
        copy.approvedBy = null;
        copy.rejectionReason = null;
        return copy;
    }

    public boolean hasFile() {
        return fileName != null;
    }

    /** Wie de factuur invoerde of als laatste klaarzette: bij vier ogen keurt een ander goed (§11.2). */
    public UUID enteredBy() {
        return submittedBy != null ? submittedBy : createdBy;
    }

    private PurchaseInvoice copy() {
        PurchaseInvoice copy = new PurchaseInvoice();
        copy.purchaseInvoiceId = purchaseInvoiceId;
        copy.supplier = supplier;
        copy.invoiceNumber = invoiceNumber;
        copy.invoiceDate = invoiceDate;
        copy.dueDate = dueDate;
        copy.totalAmount = totalAmount;
        copy.status = status;
        copy.file = file;
        copy.fileName = fileName;
        copy.fileContentType = fileContentType;
        copy.submittedAt = submittedAt;
        copy.submittedBy = submittedBy;
        copy.approvedAt = approvedAt;
        copy.approvedBy = approvedBy;
        copy.rejectionReason = rejectionReason;
        copy.createdAt = createdAt;
        copy.createdBy = createdBy;
        copy.modifiedAt = modifiedAt;
        copy.modifiedBy = modifiedBy;
        copy.tenantOrganization = tenantOrganization;
        return copy;
    }

    public UUID getPurchaseInvoiceId() {
        return purchaseInvoiceId;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public LocalDate getInvoiceDate() {
        return invoiceDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public PurchaseInvoiceStatus getStatus() {
        return status;
    }

    public byte[] getFile() {
        return file;
    }

    public String getFileName() {
        return fileName;
    }

    public String getFileContentType() {
        return fileContentType;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public UUID getSubmittedBy() {
        return submittedBy;
    }

    public LocalDateTime getApprovedAt() {
        return approvedAt;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    public String getRejectionReason() {
        return rejectionReason;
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
