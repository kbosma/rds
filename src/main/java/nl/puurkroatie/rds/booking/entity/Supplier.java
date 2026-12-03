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
        Supplier listedCopy = new Supplier(supplierId, newKey, name, telephone, true);
        listedCopy.createdAt = createdAt;
        listedCopy.createdBy = createdBy;
        listedCopy.tenantOrganization = tenantOrganization;
        return listedCopy;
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
