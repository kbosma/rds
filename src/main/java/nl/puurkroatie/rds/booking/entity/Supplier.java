package nl.puurkroatie.rds.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.common.Default;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "supplier")
public class Supplier {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "supplier_id")
    private UUID supplierId;

    /** Code; leeg bij een losse leverancier. */
    @Column(name = "key")
    private String key;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "telephone")
    private String telephone;

    /**
     * {@code false} = losse leverancier: alleen aangemaakt vanuit een inkooppost (bijvoorbeeld een webshop), niet in de
     * lijst (docs/voorstel-leveranciersbetalingen.md, §4.4). Kan later alsnog in de lijst worden opgenomen.
     */
    @Column(name = "listed", nullable = false)
    private boolean listed = true;

    /**
     * Bankgegevens (§11.3). Alleen te wijzigen via een goedgekeurde IBAN-wijziging, nooit via het gewone
     * leveranciersformulier en nooit van een factuur. {@code bankEffectiveFrom}: vanaf wanneer het IBAN in een betaalrun
     * mag (bij één goedkeurder: 24 uur na de goedkeuring).
     */
    @Column(name = "iban")
    private String iban;

    @Column(name = "bic")
    private String bic;

    @Column(name = "account_holder_name")
    private String accountHolderName;

    @Column(name = "bank_effective_from")
    private LocalDateTime bankEffectiveFrom;

    /** Betaalt niet in euro (§7.6): buiten de betaalrun, met het echte eurobedrag op betaald zetten. */
    @Column(name = "non_euro", nullable = false)
    private boolean nonEuro;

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

    protected Supplier() {
    }

    public Supplier(UUID supplierId, String key, String name) {
        this.supplierId = supplierId;
        this.key = key;
        this.name = name;
    }

    public Supplier(UUID supplierId, String key, String name, String telephone) {
        this(supplierId, key, name);
        this.telephone = telephone;
    }

    public Supplier(UUID supplierId, String key, String name, String telephone, boolean listed) {
        this(supplierId, key, name, telephone);
        this.listed = listed;
    }

    /** Een losse leverancier (zonder code, niet in de lijst), aangemaakt vanuit een inkooppost. */
    public static Supplier unlisted(String name) {
        return new Supplier(null, null, name, null, false);
    }

    /** Deze (losse) leverancier, opgenomen in de lijst met de gegeven code; aanmaakgegevens en organisatie blijven. */
    public Supplier listedAs(String newKey) {
        Supplier listedCopy = copy();
        listedCopy.key = newKey;
        listedCopy.listed = true;
        return listedCopy;
    }

    /** Deze leverancier met gewijzigde gegevens uit het leveranciersformulier; bankgegevens blijven zoals ze zijn. */
    public Supplier withDetails(String newKey, String newName, String newTelephone, boolean newNonEuro) {
        Supplier copy = copy();
        copy.key = newKey;
        copy.name = newName;
        copy.telephone = newTelephone;
        copy.nonEuro = newNonEuro;
        return copy;
    }

    /** Deze leverancier met nieuwe (goedgekeurde) bankgegevens, te gebruiken vanaf {@code effectiveFrom}. */
    public Supplier withBank(String newIban, String newBic, String newAccountHolderName, LocalDateTime effectiveFrom) {
        Supplier copy = copy();
        copy.iban = newIban;
        copy.bic = newBic;
        copy.accountHolderName = newAccountHolderName;
        copy.bankEffectiveFrom = effectiveFrom;
        return copy;
    }

    private Supplier copy() {
        Supplier copy = new Supplier(supplierId, key, name, telephone, listed);
        copy.iban = iban;
        copy.bic = bic;
        copy.accountHolderName = accountHolderName;
        copy.bankEffectiveFrom = bankEffectiveFrom;
        copy.nonEuro = nonEuro;
        copy.createdAt = createdAt;
        copy.createdBy = createdBy;
        copy.modifiedAt = modifiedAt;
        copy.modifiedBy = modifiedBy;
        copy.tenantOrganization = tenantOrganization;
        return copy;
    }

    @Default
    public Supplier(String key, String name) {
        this.key = key;
        this.name = name;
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

    public UUID getSupplierId() {
        return supplierId;
    }

    public String getKey() {
        return key;
    }

    public String getIban() {
        return iban;
    }

    public String getBic() {
        return bic;
    }

    public String getAccountHolderName() {
        return accountHolderName;
    }

    public LocalDateTime getBankEffectiveFrom() {
        return bankEffectiveFrom;
    }

    public boolean isNonEuro() {
        return nonEuro;
    }

    public String getName() {
        return name;
    }

    public String getTelephone() {
        return telephone;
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

    public boolean isListed() {
        return listed;
    }

    public UUID getTenantOrganization() {
        return tenantOrganization;
    }
}
