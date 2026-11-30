package nl.puurkroatie.rds.booking.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import nl.puurkroatie.rds.common.Default;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public class TravelerDto {

    private UUID travelerId;
    @NotNull
    private UUID bookingId;
    @NotNull
    @Size(max = 255)
    private String firstname;
    private String prefix;
    @NotNull
    @Size(max = 255)
    private String lastname;
    private String gender;
    private LocalDate birthdate;
    private String initials;
    /** Keuzes uit de vaste lijst, als tekstwaarden (bv. "vegetarisch", "noten"); leeg of ontbrekend = geen. */
    private List<String> dietaryRequirements;
    @Size(max = 500)
    private String dietaryNotes;
    /** Alleen-lezen: wanneer en door wie ("employee"/"booker") de dieetwensen het laatst wijzigden. */
    private LocalDateTime dietaryModifiedAt;
    private String dietaryModifiedBy;
    private LocalDateTime createdAt;
    private UUID createdBy;
    private LocalDateTime modifiedAt;
    private UUID modifiedBy;
    private UUID tenantOrganization;

    @Default
    public TravelerDto(UUID travelerId, UUID bookingId, String firstname, String prefix, String lastname, String gender, LocalDate birthdate, String initials,
                       List<String> dietaryRequirements, String dietaryNotes, LocalDateTime dietaryModifiedAt, String dietaryModifiedBy,
                       LocalDateTime createdAt, UUID createdBy, LocalDateTime modifiedAt, UUID modifiedBy, UUID tenantOrganization) {
        this.travelerId = travelerId;
        this.bookingId = bookingId;
        this.firstname = firstname;
        this.prefix = prefix;
        this.lastname = lastname;
        this.gender = gender;
        this.birthdate = birthdate;
        this.initials = initials;
        this.dietaryRequirements = dietaryRequirements;
        this.dietaryNotes = dietaryNotes;
        this.dietaryModifiedAt = dietaryModifiedAt;
        this.dietaryModifiedBy = dietaryModifiedBy;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.modifiedAt = modifiedAt;
        this.modifiedBy = modifiedBy;
        this.tenantOrganization = tenantOrganization;
    }

    @JsonCreator
    public TravelerDto(UUID travelerId, UUID bookingId, String firstname, String prefix, String lastname, String gender, LocalDate birthdate, String initials,
                       List<String> dietaryRequirements, String dietaryNotes,
                       LocalDateTime createdAt, UUID createdBy, LocalDateTime modifiedAt, UUID modifiedBy) {
        this.travelerId = travelerId;
        this.bookingId = bookingId;
        this.firstname = firstname;
        this.prefix = prefix;
        this.lastname = lastname;
        this.gender = gender;
        this.birthdate = birthdate;
        this.initials = initials;
        this.dietaryRequirements = dietaryRequirements;
        this.dietaryNotes = dietaryNotes;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.modifiedAt = modifiedAt;
        this.modifiedBy = modifiedBy;
    }

    public UUID getTravelerId() {
        return travelerId;
    }

    public UUID getBookingId() {
        return bookingId;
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

    public String getGender() {
        return gender;
    }

    public LocalDate getBirthdate() {
        return birthdate;
    }

    public String getInitials() {
        return initials;
    }

    public List<String> getDietaryRequirements() {
        return dietaryRequirements;
    }

    public String getDietaryNotes() {
        return dietaryNotes;
    }

    public LocalDateTime getDietaryModifiedAt() {
        return dietaryModifiedAt;
    }

    public String getDietaryModifiedBy() {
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
