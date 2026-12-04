package nl.puurkroatie.rds.purchase.sepa;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SepaTextTest {

    @Test
    void transliteratesCroatianAndOtherCharacters() {
        assertEquals("Kuca Maslina", SepaText.clean("Kuća Maslina", 70));
        assertEquals("Durdevic Zizic Sesic", SepaText.clean("Đurđević Žižić Šešić", 70));
        assertEquals("Muller + Sohne", SepaText.clean("Müller & Söhne", 70));
        assertEquals("Strasse", SepaText.clean("Straße", 70));
        assertEquals("a b", SepaText.clean("a ★ b", 70));
    }

    @Test
    void cutsAtMaximumLength() {
        assertEquals("abcde", SepaText.clean("abcdefgh", 5));
    }

    @Test
    void nextWorkingDay_skipsTheWeekend() {
        LocalDate friday = LocalDate.of(2026, 12, 4);
        assertEquals(DayOfWeek.FRIDAY, friday.getDayOfWeek());
        assertEquals(LocalDate.of(2026, 12, 7), WorkingDays.next(friday));
        assertEquals(LocalDate.of(2026, 12, 4), WorkingDays.next(LocalDate.of(2026, 12, 3)));
    }

    @Test
    void countries() {
        assertEquals("HR", Countries.isoCode("Kroatië"));
        assertEquals("HR", Countries.isoCode("Kroatie"));
        assertEquals("HR", Countries.isoCode("Croatia"));
        assertEquals("NL", Countries.isoCode("nl"));
        assertEquals(null, Countries.isoCode("Atlantis"));
    }
}
