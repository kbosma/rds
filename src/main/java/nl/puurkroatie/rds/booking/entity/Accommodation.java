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
@Table(name = "accommodation")
public class Accommodation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "accommodation_id")
    private UUID accommodationId;

    /** Code; verplicht zodra de accommodatie in de lijst staat, optioneel voor een losse accommodatie. */
    @Column(name = "key")
    private String key;

    @Column(name = "name", nullable = false)
    private String name;

    /** In de vaste lijst Accommodaties (true), of een losse accommodatie voor één boeking (false). */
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

    protected Accommodation() {
    }

    public Accommodation(UUID accommodationId, String key, String name) {
        this.accommodationId = accommodationId;
        this.key = key;
        this.name = name;
    }

    public Accommodation(UUID accommodationId, String key, String name, boolean listed) {
        this(accommodationId, key, name);
        this.listed = listed;
    }

    /** Een losse accommodatie: alleen voor één boeking, niet in de lijst. */
    public static Accommodation unlisted(String key, String name) {
        return new Accommodation(null, key, name, false);
    }

    /** Deze (losse) accommodatie, opgenomen in de lijst met de gegeven code; aanmaakgegevens en organisatie blijven. */
    public Accommodation listedAs(String key) {
        Accommodation listedCopy = new Accommodation(accommodationId, key, name, true);
        listedCopy.createdAt = createdAt;
        listedCopy.createdBy = createdBy;
        listedCopy.tenantOrganization = tenantOrganization;
        return listedCopy;
    }

    @Default
    public Accommodation(String key, String name) {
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

    public UUID getAccommodationId() {
        return accommodationId;
    }

    public String getKey() {
        return key;
    }

    public String getName() {
        return name;
    }

    public boolean isListed() {
        return listed;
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
