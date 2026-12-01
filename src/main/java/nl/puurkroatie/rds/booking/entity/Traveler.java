package nl.puurkroatie.rds.booking.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import nl.puurkroatie.rds.auth.security.TenantContext;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "traveler")
public class Traveler {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "traveler_id")
    private UUID travelerId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Booking booking;

    @Column(name = "firstname")
    private String firstname;

    @Column(name = "prefix")
    private String prefix;

    @Column(name = "lastname")
    private String lastname;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender")
    private Gender gender;

    @Column(name = "birthdate")
    private LocalDate birthdate;

    @Column(name = "initials")
    private String initials;

    /** Diëten en allergieën/intoleranties uit de vaste lijst (gezondheidsgegevens: zie het voorstel, §7). */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "traveler_dietary_requirement", joinColumns = @JoinColumn(name = "traveler_id"))
    @Column(name = "requirement", nullable = false)
    @Enumerated(EnumType.STRING)
    @BatchSize(size = 50)
    private Set<DietaryRequirement> dietaryRequirements = EnumSet.noneOf(DietaryRequirement.class);

    /** Vrije toelichting bij de dieetwensen (max. 500 tekens). */
    @Column(name = "dietary_notes")
    private String dietaryNotes;

    /** Wanneer de dieetwensen het laatst wijzigden; leeg als ze nooit zijn ingevuld. */
    @Column(name = "dietary_modified_at")
    private LocalDateTime dietaryModifiedAt;

    /** Door wie (medewerker of boeker) de dieetwensen het laatst wijzigden. */
    @Enumerated(EnumType.STRING)
    @Column(name = "dietary_modified_by")
    private DietarySource dietaryModifiedBy;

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

    protected Traveler() {
    }

    public Traveler(UUID travelerId, Booking booking, String firstname, String prefix, String lastname, Gender gender, LocalDate birthdate, String initials) {
        this.travelerId = travelerId;
        this.booking = booking;
        this.firstname = firstname;
        this.prefix = prefix;
        this.lastname = lastname;
        this.gender = gender;
        this.birthdate = birthdate;
        this.initials = initials;
    }

    /**
     * Reiziger met dieetwensen. {@code dietaryModifiedAt}/{@code dietaryModifiedBy} zeggen wanneer en door wie die het
     * laatst wijzigden; de service bepaalt ze (alleen bij een echte wijziging).
     */
    public Traveler(UUID travelerId, Booking booking, String firstname, String prefix, String lastname, Gender gender,
                    LocalDate birthdate, String initials, Set<DietaryRequirement> dietaryRequirements, String dietaryNotes,
                    LocalDateTime dietaryModifiedAt, DietarySource dietaryModifiedBy) {
        this(travelerId, booking, firstname, prefix, lastname, gender, birthdate, initials);
        this.dietaryRequirements = dietaryRequirements == null || dietaryRequirements.isEmpty()
                ? EnumSet.noneOf(DietaryRequirement.class)
                : EnumSet.copyOf(dietaryRequirements);
        this.dietaryNotes = dietaryNotes;
        this.dietaryModifiedAt = dietaryModifiedAt;
        this.dietaryModifiedBy = dietaryModifiedBy;
    }

    public Traveler(Booking booking, String firstname, String prefix, String lastname, Gender gender, LocalDate birthdate, String initials) {
        this.booking = booking;
        this.firstname = firstname;
        this.prefix = prefix;
        this.lastname = lastname;
        this.gender = gender;
        this.birthdate = birthdate;
        this.initials = initials;
    }

    /**
     * Bijgewerkte reiziger (dit object) met de aanmaakgegevens en organisatie van {@code existing}. Zonder dit zouden
     * die bij het opslaan (merge) in het geheugen leeg worden, en zo ook in de response en in de rest van de
     * transactie terechtkomen (in de database blijven ze staan: de kolommen zijn niet bij te werken).
     */
    public Traveler withCreationOf(Traveler existing) {
        this.createdAt = existing.createdAt;
        this.createdBy = existing.createdBy;
        this.tenantOrganization = existing.tenantOrganization;
        return this;
    }

    /**
     * Dezelfde reiziger met andere dieetwensen (alle andere gegevens, aanmaakgegevens en organisatie blijven). Voor
     * het boekerportaal: de boeker wijzigt alleen zijn dieetwensen.
     */
    public Traveler withDietary(Set<DietaryRequirement> requirements, String notes, LocalDateTime at, DietarySource by) {
        return new Traveler(travelerId, booking, firstname, prefix, lastname, gender, birthdate, initials,
                requirements, notes, at, by).withCreationOf(this);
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

    public UUID getTravelerId() {
        return travelerId;
    }

    public Booking getBooking() {
        return booking;
    }

    public String getFirstname() {
        return firstname;
    }

    public String getPrefix() {
        return prefix;
    }

    public String getLastname() {
        return lastname;
    }

    public Gender getGender() {
        return gender;
    }

    public LocalDate getBirthdate() {
        return birthdate;
    }

    public String getInitials() {
        return initials;
    }

    /** Alleen-lezen; gesorteerd in de volgorde van de vaste lijst. */
    public Set<DietaryRequirement> getDietaryRequirements() {
        return dietaryRequirements.isEmpty()
                ? Collections.unmodifiableSet(EnumSet.noneOf(DietaryRequirement.class))
                : Collections.unmodifiableSet(EnumSet.copyOf(dietaryRequirements));
    }

    public String getDietaryNotes() {
        return dietaryNotes;
    }

    public LocalDateTime getDietaryModifiedAt() {
        return dietaryModifiedAt;
    }

    public DietarySource getDietaryModifiedBy() {
        return dietaryModifiedBy;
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
