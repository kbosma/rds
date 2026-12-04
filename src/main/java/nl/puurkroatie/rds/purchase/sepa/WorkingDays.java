package nl.puurkroatie.rds.purchase.sepa;

import java.time.DayOfWeek;
import java.time.LocalDate;

/** Werkdagen voor de uitvoeringsdatum van een betaalrun (§7.5): maandag tot en met vrijdag. */
public final class WorkingDays {

    private WorkingDays() {
    }

    /** De eerstvolgende werkdag ná {@code date}. */
    public static LocalDate next(LocalDate date) {
        LocalDate next = date.plusDays(1);
        while (next.getDayOfWeek() == DayOfWeek.SATURDAY || next.getDayOfWeek() == DayOfWeek.SUNDAY) {
            next = next.plusDays(1);
        }
        return next;
    }
}
