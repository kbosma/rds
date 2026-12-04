package nl.puurkroatie.rds.purchase.entity;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import nl.puurkroatie.rds.auth.security.TenantContext;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Een gemaakte export naar de boekhouding (§13.4): het zipbestand wordt bewaard en kan opnieuw worden gedownload. */
@Entity
@Table(name = "accounting_export")
public class AccountingExport {

    /** Het enige formaat in fase 3. */
    public static final String FORMAT_CSV_ZIP = "CSV_ZIP";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "accounting_export_id")
    private UUID accountingExportId;

    @Column(name = "period_from", nullable = false)
    private LocalDate periodFrom;

    @Column(name = "period_until", nullable = false)
    private LocalDate periodUntil;

    @Column(name = "format", nullable = false)
    private String format;

    @Basic(fetch = FetchType.LAZY)
    @Column(name = "file", nullable = false, columnDefinition = "bytea")
    private byte[] file;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "item_count", nullable = false)
    private int itemCount;

    @Column(name = "correction_count", nullable = false)
    private int correctionCount;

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

    protected AccountingExport() {
    }

    public AccountingExport(LocalDate periodFrom, LocalDate periodUntil, String format, byte[] file, String fileName,
                            int itemCount, int correctionCount) {
        this.periodFrom = periodFrom;
        this.periodUntil = periodUntil;
        this.format = format;
        this.file = file;
        this.fileName = fileName;
        this.itemCount = itemCount;
        this.correctionCount = correctionCount;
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

    public UUID getAccountingExportId() {
        return accountingExportId;
    }

    public LocalDate getPeriodFrom() {
        return periodFrom;
    }

    public LocalDate getPeriodUntil() {
        return periodUntil;
    }

    public String getFormat() {
        return format;
    }

    public byte[] getFile() {
        return file;
    }

    public String getFileName() {
        return fileName;
    }

    public int getItemCount() {
        return itemCount;
    }

    public int getCorrectionCount() {
        return correctionCount;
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
