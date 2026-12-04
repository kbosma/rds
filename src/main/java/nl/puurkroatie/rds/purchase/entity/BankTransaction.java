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
 * Een regel uit een ingelezen bankafschrift (§9): een afschrijving, of een terugboeking van een eigen overboeking.
 * Gekoppeld aan een betaling aan een leverancier, gemarkeerd als "hoort niet bij het reisdossier", of nog te koppelen.
 */
@Entity
@Table(name = "bank_transaction")
public class BankTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "bank_transaction_id")
    private UUID bankTransactionId;

    @Column(name = "account_iban", nullable = false)
    private String accountIban;

    @Column(name = "booking_date", nullable = false)
    private LocalDate bookingDate;

    /** Negatief = afschrijving, positief = terugboeking. */
    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    @Column(name = "counterparty_iban")
    private String counterpartyIban;

    @Column(name = "counterparty_name")
    private String counterpartyName;

    @Column(name = "description")
    private String description;

    @Column(name = "end_to_end_id")
    private String endToEndId;

    @Column(name = "bank_reference", nullable = false)
    private String bankReference;

    @Column(name = "file_name")
    private String fileName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_payment_id")
    private SupplierPayment supplierPayment;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_type")
    private BankTransactionMatch matchType;

    @Column(name = "matched_at")
    private LocalDateTime matchedAt;

    /** Wie koppelde; leeg bij automatisch koppelen. */
    @Column(name = "matched_by")
    private UUID matchedBy;

    @Column(name = "ignored", nullable = false)
    private boolean ignored;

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

    protected BankTransaction() {
    }

    public BankTransaction(String accountIban, LocalDate bookingDate, BigDecimal amount, String counterpartyIban,
                           String counterpartyName, String description, String endToEndId, String bankReference,
                           String fileName) {
        this.accountIban = accountIban;
        this.bookingDate = bookingDate;
        this.amount = amount;
        this.counterpartyIban = counterpartyIban;
        this.counterpartyName = counterpartyName;
        this.description = description;
        this.endToEndId = endToEndId;
        this.bankReference = bankReference;
        this.fileName = fileName;
    }

    /** Gekoppeld aan een betaling; {@code by} is leeg bij automatisch koppelen. */
    public BankTransaction matched(SupplierPayment payment, BankTransactionMatch type, LocalDateTime at, UUID by) {
        BankTransaction copy = copy();
        copy.supplierPayment = payment;
        copy.matchType = type;
        copy.matchedAt = at;
        copy.matchedBy = by;
        copy.ignored = false;
        return copy;
    }

    /** Weer nog te koppelen. */
    public BankTransaction unmatched() {
        BankTransaction copy = copy();
        copy.supplierPayment = null;
        copy.matchType = null;
        copy.matchedAt = null;
        copy.matchedBy = null;
        copy.ignored = false;
        return copy;
    }

    /** "Hoort niet bij het reisdossier" (of dat ongedaan maken). */
    public BankTransaction withIgnored(boolean newIgnored, LocalDateTime at, UUID by) {
        BankTransaction copy = unmatched();
        copy.ignored = newIgnored;
        copy.matchedAt = newIgnored ? at : null;
        copy.matchedBy = newIgnored ? by : null;
        return copy;
    }

    public boolean isOpen() {
        return matchType == null && !ignored;
    }

    public boolean isDebit() {
        return amount.signum() < 0;
    }

    private BankTransaction copy() {
        BankTransaction copy = new BankTransaction();
        copy.bankTransactionId = bankTransactionId;
        copy.accountIban = accountIban;
        copy.bookingDate = bookingDate;
        copy.amount = amount;
        copy.counterpartyIban = counterpartyIban;
        copy.counterpartyName = counterpartyName;
        copy.description = description;
        copy.endToEndId = endToEndId;
        copy.bankReference = bankReference;
        copy.fileName = fileName;
        copy.supplierPayment = supplierPayment;
        copy.matchType = matchType;
        copy.matchedAt = matchedAt;
        copy.matchedBy = matchedBy;
        copy.ignored = ignored;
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

    public UUID getBankTransactionId() {
        return bankTransactionId;
    }

    public String getAccountIban() {
        return accountIban;
    }

    public LocalDate getBookingDate() {
        return bookingDate;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCounterpartyIban() {
        return counterpartyIban;
    }

    public String getCounterpartyName() {
        return counterpartyName;
    }

    public String getDescription() {
        return description;
    }

    public String getEndToEndId() {
        return endToEndId;
    }

    public String getBankReference() {
        return bankReference;
    }

    public String getFileName() {
        return fileName;
    }

    public SupplierPayment getSupplierPayment() {
        return supplierPayment;
    }

    public BankTransactionMatch getMatchType() {
        return matchType;
    }

    public LocalDateTime getMatchedAt() {
        return matchedAt;
    }

    public UUID getMatchedBy() {
        return matchedBy;
    }

    public boolean isIgnored() {
        return ignored;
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
