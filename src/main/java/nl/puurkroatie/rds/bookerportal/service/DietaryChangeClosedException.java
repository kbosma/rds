package nl.puurkroatie.rds.bookerportal.service;

import java.time.LocalDate;

/** De boeker probeert dieetwensen te wijzigen na de laatste wijzigdag (geeft een 400 via de globale handler). */
public class DietaryChangeClosedException extends RuntimeException {

    public DietaryChangeClosedException(LocalDate lastChangeDate) {
        super("Dieetwensen konden gewijzigd worden tot en met " + lastChangeDate + "; neem contact op met de organisatie");
    }
}
