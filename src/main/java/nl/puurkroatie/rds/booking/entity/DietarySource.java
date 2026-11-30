package nl.puurkroatie.rds.booking.entity;

/** Wie de dieetwensen van een reiziger het laatst wijzigde: een medewerker of de boeker zelf (via het portaal). */
public enum DietarySource {

    EMPLOYEE, BOOKER;

    public String toValue() {
        return name().toLowerCase();
    }
}
