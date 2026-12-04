package nl.puurkroatie.rds.purchase.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenCostMatcherTest {

    /** De boottocht van §6.2: Jansen (4), 17-06, € 240, ref. PT-4410, boeking 2027-041. */
    private static final OpenCostMatcher.Candidate BOAT = new OpenCostMatcher.Candidate(
            List.of("Peter Jansen", "Anna de Vries-Jansen"), LocalDate.of(2027, 6, 17), LocalDate.of(2027, 6, 17),
            List.of(new BigDecimal("240.00")), List.of("Boottocht Kornati"), List.of("2027-041", "PT-4410"));

    /** Een verblijf van 10 tot 17 juli bij Villa Maslina. */
    private static final OpenCostMatcher.Candidate STAY = new OpenCostMatcher.Candidate(
            List.of("Đurđa Kovačević"), LocalDate.of(2027, 7, 10), LocalDate.of(2027, 7, 17),
            List.of(new BigDecimal("1400.00")), List.of("Verblijf", "Villa Maslina"), List.of("2027-047"));

    @Test
    void name_partOrOtherSpelling() {
        assertTrue(OpenCostMatcher.matches("jans", BOAT));
        assertTrue(OpenCostMatcher.matches("Janssen", BOAT), "Eén letter verschil");
        assertTrue(OpenCostMatcher.matches("vries", BOAT), "Ook de andere reizigers");
        assertTrue(OpenCostMatcher.matches("kovacevic", STAY), "Zonder accenten");
        assertTrue(OpenCostMatcher.matches("durda", STAY));
        assertFalse(OpenCostMatcher.matches("bakker", BOAT));
        assertFalse(OpenCostMatcher.matches("ja", STAY));
    }

    @Test
    void date_inSeveralNotations_andWithinAStay() {
        assertTrue(OpenCostMatcher.matches("17-06", BOAT));
        assertTrue(OpenCostMatcher.matches("17.6.", BOAT));
        assertTrue(OpenCostMatcher.matches("17 juni", BOAT));
        assertTrue(OpenCostMatcher.matches("17/06/2027", BOAT));
        assertFalse(OpenCostMatcher.matches("17-06-2026", BOAT));
        assertTrue(OpenCostMatcher.matches("12-07", STAY), "Een dag midden in het verblijf");
        assertFalse(OpenCostMatcher.matches("18-07", STAY));
    }

    @Test
    void amount_withinTolerance() {
        assertTrue(OpenCostMatcher.matches("240", BOAT));
        assertTrue(OpenCostMatcher.matches("€241,50", BOAT));
        assertFalse(OpenCostMatcher.matches("260", BOAT));
    }

    @Test
    void wordAndNumber() {
        assertTrue(OpenCostMatcher.matches("boot", BOAT));
        assertTrue(OpenCostMatcher.matches("maslina", STAY));
        assertTrue(OpenCostMatcher.matches("PT-4410", BOAT));
        assertTrue(OpenCostMatcher.matches("2027-041", BOAT));
    }

    @Test
    void allWordsMustMatch_example() {
        assertTrue(OpenCostMatcher.matches("17.06 boat jans", new OpenCostMatcher.Candidate(BOAT.names(), BOAT.from(),
                BOAT.until(), BOAT.amounts(), List.of("Boat trip"), BOAT.numbers())));
        assertFalse(OpenCostMatcher.matches("jans maslina", BOAT));
        assertTrue(OpenCostMatcher.matches("  ", BOAT), "Lege zoektekst past altijd");
    }

    @Test
    void tokens_turnWrittenDatesIntoOne() {
        assertEquals(List.of("17-6", "boot"), OpenCostMatcher.tokens("17 juni, boot"));
    }
}
