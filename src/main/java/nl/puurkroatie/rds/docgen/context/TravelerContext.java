package nl.puurkroatie.rds.docgen.context;

import java.time.LocalDate;

public class TravelerContext {

    private String firstname;
    private String prefix;
    private String lastname;
    private String gender;
    private LocalDate birthdate;
    private String initials;
    /** Diëten, met komma's (bv. "vegetarisch"); leeg = geen. Nooit null, zodat ${t.diets} in een template werkt. */
    private String diets = "";
    /** Allergieën/intoleranties, met komma's (bv. "gluten, noten"); leeg = geen. */
    private String allergies = "";
    /** Vrije toelichting bij de dieetwensen; leeg = geen. */
    private String dietaryNotes = "";

    public TravelerContext(String firstname, String prefix, String lastname, String gender, LocalDate birthdate, String initials) {
        this.firstname = firstname;
        this.prefix = prefix;
        this.lastname = lastname;
        this.gender = gender;
        this.birthdate = birthdate;
        this.initials = initials;
    }

    /** Reiziger met dieetwensen (lege waarden worden lege tekst, zodat een template er geen fout op geeft). */
    public TravelerContext(String firstname, String prefix, String lastname, String gender, LocalDate birthdate, String initials,
                           String diets, String allergies, String dietaryNotes) {
        this(firstname, prefix, lastname, gender, birthdate, initials);
        this.diets = diets == null ? "" : diets;
        this.allergies = allergies == null ? "" : allergies;
        this.dietaryNotes = dietaryNotes == null ? "" : dietaryNotes;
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

    public String getDiets() {
        return diets;
    }

    public String getAllergies() {
        return allergies;
    }

    public String getDietaryNotes() {
        return dietaryNotes;
    }
}
