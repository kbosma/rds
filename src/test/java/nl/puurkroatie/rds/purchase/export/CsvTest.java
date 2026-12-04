package nl.puurkroatie.rds.purchase.export;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvTest {

    @Test
    void valuesAreFormattedForADutchSpreadsheet() {
        assertEquals("1234,50", Csv.format(new BigDecimal("1234.5")));
        assertEquals("-3,00", Csv.format(new BigDecimal("-3")));
        assertEquals("2026-07-01", Csv.format(LocalDate.of(2026, 7, 1)));
        assertEquals("ja", Csv.format(true));
        assertEquals("", Csv.format(null));
        assertEquals("F-1, F-2", Csv.format(List.of("F-1", "F-2")));
    }

    @Test
    void separatorsAndQuotesAreEscaped_andFormulasDefused() {
        assertEquals("\"Villa; Maslina\"", Csv.format("Villa; Maslina"));
        assertEquals("\"Hotel \"\"Zagreb\"\"\"", Csv.format("Hotel \"Zagreb\""));
        assertEquals("'=SUM(A1)", Csv.format("=SUM(A1)"));
        assertEquals("'-10", Csv.format("-10"));
    }

    @Test
    void fileStartsWithABom_andUsesCrLf() {
        String text = new String(new Csv("A", "B").row("x", new BigDecimal("1.00")).bytes(), StandardCharsets.UTF_8);
        assertTrue(text.startsWith("﻿A;B\r\n"));
        assertTrue(text.endsWith("x;1,00\r\n"));
    }

    @Test
    void safeFileNames() {
        assertEquals("Kuca-Maslina", CsvZipExporter.safe("Kuća Maslina"));
        assertEquals("F-2026-118", CsvZipExporter.safe("F/2026/118"));
        assertEquals("onbekend", CsvZipExporter.safe(" "));
        assertEquals("etc-passwd", CsvZipExporter.safe("../etc/passwd"));
    }
}
