package nl.puurkroatie.rds.purchase.export;

/**
 * De aansluiting voor de boekhouding (§13.1): één vaste aansluiting, waar verschillende "stekkers" op passen. De eerste
 * is de generieke CSV-zip; een koppeling met een specifiek pakket kan later een extra uitvoering zijn.
 */
public interface AccountingExporter {

    /** Het formaat, zoals het in {@code accounting_export.format} staat. */
    String format();

    ExportFile write(ExportBundle bundle);

    /** Het gemaakte bestand. */
    record ExportFile(byte[] content, String fileName, String contentType) {
    }
}
