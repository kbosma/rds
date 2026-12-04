package nl.puurkroatie.rds.purchase.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** De voorbeelden uit §6.5: de kleinste van € 5 en 2%, in beide richtingen. */
class InvoiceToleranceTest {

    @ParameterizedTest
    @CsvSource({
            "240.00, 241.00, 4.80, true",
            "1000.00, 1004.00, 5.00, true",
            "1000.00, 1012.00, 5.00, false",
            "60.00, 62.00, 1.20, false",
            "1000.00, 940.00, 5.00, false",
            "1000.00, 995.00, 5.00, true"
    })
    void examples(String agreed, String invoiced, String limit, boolean within) {
        assertEquals(new BigDecimal(limit), InvoiceTolerance.limit(new BigDecimal(agreed)));
        assertEquals(within, InvoiceTolerance.within(new BigDecimal(agreed), new BigDecimal(invoiced)));
    }
}
