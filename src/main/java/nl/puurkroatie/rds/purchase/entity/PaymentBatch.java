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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Een betaalrun (§7): alle vrijgegeven en vervallen termijnen tot een datum, één overboeking per leverancier. Na
 * goedkeuring maakt RDS het betaalbestand (pain.001); de organisatie tekent bij de bank.
 */
@Entity
@Table(name = "payment_batch")
public class PaymentBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "payment_batch_id")
    private UUID paymentBatchId;

    @Column(name = "pay_until_date", nullable = false)
    private LocalDate payUntilDate;

    @Column(name = "execution_date", nullable = false)
    private LocalDate executionDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_bank_account_id", nullable = false)
    private OrganizationBankAccount bankAccount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private PaymentBatchStatus status;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "pain001_file", columnDefinition = "bytea")
    private byte[] pain001File;

    @Column(name = "file_created_at")
    private LocalDateTime fileCreatedAt;

    @Column(name = "file_created_by")
    private UUID fileCreatedBy;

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

    protected PaymentBatch() {
    }

    /** Een nieuwe betaalrun (status DRAFT). */
    public PaymentBatch(LocalDate payUntilDate, LocalDate executionDate, OrganizationBankAccount bankAccount) {
        this.payUntilDate = payUntilDate;
        this.executionDate = executionDate;
        this.bankAccount = bankAccount;
        this.status = PaymentBatchStatus.DRAFT;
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

    public PaymentBatch approved(LocalDateTime at, UUID accountId) {
        PaymentBatch copy = copy();
        copy.status = PaymentBatchStatus.APPROVED;
        copy.approvedAt = at;
        copy.approvedBy = accountId;
        return copy;
    }

    public PaymentBatch withFile(byte[] file, LocalDateTime at, UUID accountId) {
        PaymentBatch copy = copy();
        copy.status = PaymentBatchStatus.FILE_CREATED;
        copy.pain001File = file;
        copy.fileCreatedAt = at;
        copy.fileCreatedBy = accountId;
        return copy;
    }

    public PaymentBatch withStatus(PaymentBatchStatus newStatus) {
        PaymentBatch copy = copy();
        copy.status = newStatus;
        return copy;
    }

    private PaymentBatch copy() {
        PaymentBatch copy = new PaymentBatch();
        copy.paymentBatchId = paymentBatchId;
        copy.payUntilDate = payUntilDate;
        copy.executionDate = executionDate;
        copy.bankAccount = bankAccount;
        copy.status = status;
        copy.approvedAt = approvedAt;
        copy.approvedBy = approvedBy;
        copy.pain001File = pain001File;
        copy.fileCreatedAt = fileCreatedAt;
        copy.fileCreatedBy = fileCreatedBy;
        copy.createdAt = createdAt;
        copy.createdBy = createdBy;
        copy.modifiedAt = modifiedAt;
        copy.modifiedBy = modifiedBy;
        copy.tenantOrganization = tenantOrganization;
        return copy;
    }

    public UUID getPaymentBatchId() {
        return paymentBatchId;
    }

    public LocalDate getPayUntilDate() {
        return payUntilDate;
    }

    public LocalDate getExecutionDate() {
        return executionDate;
    }

    public OrganizationBankAccount getBankAccount() {
        return bankAccount;
    }

    public PaymentBatchStatus getStatus() {
        return status;
    }

    public LocalDateTime getApprovedAt() {
        return approvedAt;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    public byte[] getPain001File() {
        return pain001File;
    }

    public LocalDateTime getFileCreatedAt() {
        return fileCreatedAt;
    }

    public UUID getFileCreatedBy() {
        return fileCreatedBy;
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
