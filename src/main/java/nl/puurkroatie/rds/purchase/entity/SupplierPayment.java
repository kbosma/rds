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
 * Eén betaling aan een leverancier: een overboeking of een directe aankoop (§14). Handmatig vastgelegd (status PAID, met
 * optioneel een bewijs), of klaargezet in een betaalrun (PREPARED → SENT → PAID / FAILED, §7.4). Welk deel bij welk
 * termijn hoort, staat in {@link SupplierPaymentAllocation}.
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

    /** De betaalrun waarin deze overboeking zit; leeg bij een handmatig vastgelegde betaling. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_batch_id")
    private PaymentBatch paymentBatch;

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

    /** Betaalkenmerk (EndToEndId) in het betaalbestand en op het bankafschrift. */
    @Column(name = "end_to_end_id")
    private String endToEndId;

    /** IBAN, BIC en tenaamstelling zoals ze waren toen de overboeking werd klaargezet (§11.3). */
    @Column(name = "iban_snapshot")
    private String ibanSnapshot;

    @Column(name = "bic_snapshot")
    private String bicSnapshot;

    @Column(name = "account_holder_snapshot")
    private String accountHolderSnapshot;

    /** Omschrijving van de overboeking, hooguit 140 tekens. */
    @Column(name = "remittance_info")
    private String remittanceInfo;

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

    /**
     * Een overboeking in een betaalrun (status PREPARED), met een snapshot van de bankgegevens van de leverancier.
     * De uitvoeringsdatum van de run is de verwachte betaaldatum.
     */
    public static SupplierPayment prepared(PaymentBatch batch, Supplier supplier, BigDecimal amount, String endToEndId,
                                           String remittanceInfo) {
        SupplierPayment payment = new SupplierPayment();
        payment.paymentBatch = batch;
        payment.supplier = supplier;
        payment.paymentMethod = SupplierPaymentMethod.TRANSFER;
        payment.amount = amount;
        payment.paymentDate = batch.getExecutionDate();
        payment.status = SupplierPaymentStatus.PREPARED;
        payment.endToEndId = endToEndId;
        payment.ibanSnapshot = supplier.getIban();
        payment.bicSnapshot = supplier.getBic();
        payment.accountHolderSnapshot = supplier.getAccountHolderName();
        payment.remittanceInfo = remittanceInfo;
        return payment;
    }

    /** Deze betaling met een (nieuw) bewijs. */
    public SupplierPayment withReceipt(byte[] file, String fileName, String contentType) {
        SupplierPayment copy = copy();
        copy.receiptFile = file;
        copy.receiptFileName = fileName;
        copy.receiptContentType = contentType;
        return copy;
    }

    /** Deze overboeking met een ander bedrag en omschrijving (na het weghalen van een post uit de betaalrun). */
    public SupplierPayment withAmount(BigDecimal newAmount, String newRemittanceInfo) {
        SupplierPayment copy = copy();
        copy.amount = newAmount;
        copy.remittanceInfo = newRemittanceInfo;
        return copy;
    }

    /** Deze overboeking met een nieuwe status; bij PAID met de betaaldatum. */
    public SupplierPayment withStatus(SupplierPaymentStatus newStatus, LocalDate newPaymentDate, String newNote) {
        SupplierPayment copy = copy();
        copy.status = newStatus;
        if (newPaymentDate != null) {
            copy.paymentDate = newPaymentDate;
        }
        if (newNote != null) {
            copy.note = newNote;
        }
        return copy;
    }

    /** Klaargezet of verstuurd: het geld is (nog) niet weg, maar het termijn mag niet nog eens worden betaald. */
    public boolean isPending() {
        return status == SupplierPaymentStatus.PREPARED || status == SupplierPaymentStatus.SENT;
    }

    private SupplierPayment copy() {
        SupplierPayment copy = new SupplierPayment();
        copy.supplierPaymentId = supplierPaymentId;
        copy.supplier = supplier;
        copy.paymentBatch = paymentBatch;
        copy.paymentMethod = paymentMethod;
        copy.amount = amount;
        copy.paymentDate = paymentDate;
        copy.status = status;
        copy.note = note;
        copy.endToEndId = endToEndId;
        copy.ibanSnapshot = ibanSnapshot;
        copy.bicSnapshot = bicSnapshot;
        copy.accountHolderSnapshot = accountHolderSnapshot;
        copy.remittanceInfo = remittanceInfo;
        copy.receiptFile = receiptFile;
        copy.receiptFileName = receiptFileName;
        copy.receiptContentType = receiptContentType;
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

    public PaymentBatch getPaymentBatch() {
        return paymentBatch;
    }

    public String getEndToEndId() {
        return endToEndId;
    }

    public String getIbanSnapshot() {
        return ibanSnapshot;
    }

    public String getBicSnapshot() {
        return bicSnapshot;
    }

    public String getAccountHolderSnapshot() {
        return accountHolderSnapshot;
    }

    public String getRemittanceInfo() {
        return remittanceInfo;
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
