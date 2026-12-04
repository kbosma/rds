package nl.puurkroatie.rds.purchase.export;

import nl.puurkroatie.rds.purchase.entity.AccountingExport;
import nl.puurkroatie.rds.purchase.entity.CostCategory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * De generieke export (§13.4): CSV-bestanden en de pdf's van facturen en bonnen in één zip. Elk pakket en elke
 * boekhouder kan CSV inlezen of in een spreadsheet openen. Alle bedragen zijn in euro's, inclusief btw (§12.5).
 */
@Component
public class CsvZipExporter implements AccountingExporter {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm");

    @Override
    public String format() {
        return AccountingExport.FORMAT_CSV_ZIP;
    }

    @Override
    public ExportFile write(ExportBundle bundle) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            Set<String> names = new HashSet<>();
            add(zip, "LEESMIJ.txt", readme(bundle).getBytes(StandardCharsets.UTF_8));
            add(zip, "overzicht.csv", overview(bundle));
            add(zip, "inkoopfacturen.csv", invoices(bundle, zip, names));
            add(zip, "betalingen.csv", payments(bundle, false, zip, names));
            add(zip, "directe-aankopen.csv", payments(bundle, true, zip, names));
            add(zip, "verkoop.csv", sales(bundle));
            add(zip, "ontvangsten.csv", receipts(bundle));
            add(zip, "marge-per-reis.csv", margins(bundle));
            add(zip, "prijswijzigingen.csv", priceChanges(bundle));
        } catch (IOException e) {
            throw new UncheckedIOException("De export kon niet worden gemaakt", e);
        }
        String fileName = "export-boekhouding-" + bundle.from() + "-tm-" + bundle.until() + "-"
                + bundle.createdAt().format(STAMP) + ".zip";
        return new ExportFile(bytes.toByteArray(), fileName, "application/zip");
    }

    private static byte[] overview(ExportBundle bundle) {
        ExportBundle.Period p = bundle.period();
        return new Csv("Onderdeel", "Bedrag")
                .row("Periode", bundle.from() + " t/m " + bundle.until())
                .row("Aantal reizen met vertrek in de periode", p.bookingCount())
                .row("Verkocht", p.sold())
                .row("Ontvangen van boekers", p.received())
                .row("Ingekocht (afgesproken)", p.purchased())
                .row("Betaald aan leveranciers", p.paid())
                .row("Marge (voor btw)", p.margin())
                .row("Marge (voor btw) in %", p.marginPercentage())
                .bytes();
    }

    private static byte[] invoices(ExportBundle bundle, ZipOutputStream zip, Set<String> names) throws IOException {
        Csv csv = new Csv("Factuurnummer", "Factuurdatum", "Vervaldatum", "Leverancier", "IBAN leverancier",
                "Totaal factuur", "Regel", "Omschrijving", "Bedrag regel", "Soort", "Boekingsnummer", "Bestand", "Correctie");
        for (ExportBundle.Invoice invoice : bundle.invoices()) {
            String file = null;
            if (invoice.file() != null) {
                file = unique(names, "facturen/" + safe(invoice.supplierName()) + "-" + safe(invoice.invoiceNumber())
                        + extension(invoice.fileName(), invoice.contentType()));
                add(zip, file, invoice.file());
            }
            int number = 1;
            for (ExportBundle.InvoiceLine line : invoice.lines()) {
                csv.row(invoice.invoiceNumber(), invoice.invoiceDate(), invoice.dueDate(), invoice.supplierName(),
                        invoice.supplierIban(), invoice.totalAmount(), number++, line.description(), line.amount(),
                        category(line.category()), line.bookingNumber(), file, invoice.correction());
            }
        }
        return csv.bytes();
    }

    private static byte[] payments(ExportBundle bundle, boolean direct, ZipOutputStream zip, Set<String> names)
            throws IOException {
        Csv csv = direct
                ? new Csv("Datum", "Verkoper", "Bedrag", "Betaalwijze", "Boekingsnummer", "Omschrijving", "Soort",
                "Bedrag per boeking", "Notitie", "Bon", "Correctie", "Vervallen")
                : new Csv("Datum", "Leverancier", "IBAN", "Bedrag", "Betaalwijze", "Betaalkenmerk", "Omschrijving overboeking",
                "Facturen", "Boekingsnummer", "Inkooppost", "Termijn", "Bedrag termijn", "Correctie", "Vervallen");
        for (ExportBundle.Payment payment : bundle.payments()) {
            if (payment.direct() != direct) {
                continue;
            }
            String receipt = null;
            if (payment.receipt() != null) {
                receipt = unique(names, "bonnen/" + payment.paymentDate() + "-" + safe(payment.supplierName())
                        + extension(payment.receiptFileName(), payment.receiptContentType()));
                add(zip, receipt, payment.receipt());
            }
            for (ExportBundle.Allocation a : payment.allocations()) {
                if (direct) {
                    csv.row(payment.paymentDate(), payment.supplierName(), payment.amount(), payment.method(),
                            a.bookingNumber(), a.description(), category(a.category()), a.amount(), payment.note(), receipt,
                            payment.correction(), payment.withdrawn());
                } else {
                    csv.row(payment.paymentDate(), payment.supplierName(), payment.iban(), payment.amount(),
                            payment.method(), payment.endToEndId(), payment.remittanceInfo(), payment.invoiceNumbers(),
                            a.bookingNumber(), a.description(), a.installmentKind(), a.amount(), payment.correction(),
                            payment.withdrawn());
                }
            }
        }
        return csv.bytes();
    }

    private static byte[] sales(ExportBundle bundle) {
        Csv csv = new Csv("Boekingsnummer", "Boeker", "Vertrek", "Terug", "Soort", "Bedrag", "Correctie");
        for (ExportBundle.Trip trip : bundle.trips()) {
            for (Map.Entry<CostCategory, BigDecimal> sale : trip.salesPerCategory().entrySet()) {
                csv.row(trip.bookingNumber(), trip.bookerName(), trip.departure(), trip.returnDate(),
                        category(sale.getKey()), sale.getValue(), trip.correction());
            }
        }
        return csv.bytes();
    }

    private static byte[] receipts(ExportBundle bundle) {
        Csv csv = new Csv("Datum", "Boekingsnummer", "Bedrag", "Mollie-kenmerk", "Betaalmethode", "Omschrijving", "Correctie");
        bundle.receipts().forEach(r -> csv.row(r.date(), r.bookingNumber(), r.amount(), r.mollieId(), r.method(),
                r.description(), r.correction()));
        return csv.bytes();
    }

    private static byte[] margins(ExportBundle bundle) {
        Csv csv = new Csv("Boekingsnummer", "Boeker", "Vertrek", "Terug", "Verkocht", "Ontvangen", "Ingekocht", "Betaald",
                "Marge (voor btw)", "Marge %", "Correctie");
        bundle.trips().forEach(t -> csv.row(t.bookingNumber(), t.bookerName(), t.departure(), t.returnDate(), t.sold(),
                t.received(), t.purchased(), t.paid(), t.margin(), t.marginPercentage(), t.correction()));
        return csv.bytes();
    }

    private static byte[] priceChanges(ExportBundle bundle) {
        Csv csv = new Csv("Datum", "Boekingsnummer", "Inkooppost", "Leverancier", "Oud bedrag", "Nieuw bedrag", "Verschil",
                "Reden", "Factuurnummer", "Automatisch", "Correctie");
        bundle.priceChanges().forEach(p -> csv.row(p.changedAt(), p.bookingNumber(), p.costDescription(),
                p.supplierName(), p.oldPrice(), p.newPrice(), p.newPrice().subtract(p.oldPrice()), p.reason(),
                p.invoiceNumber(), p.automatic(), p.correction()));
        return csv.bytes();
    }

    private static String readme(ExportBundle bundle) {
        return """
                Export naar de boekhouding uit RDS
                Periode: %s t/m %s (gemaakt op %s)

                Alle bedragen zijn in euro's en inclusief btw. RDS legt geen btw vast: de btw staat op de pdf van
                elke factuur (map facturen) of bon (map bonnen).

                In deze export zit alles uit de periode dat nog niet eerder is geexporteerd. Is iets na een eerdere
                export gewijzigd, dan staat het er opnieuw in met "ja" in de kolom Correctie: de nieuwe regel
                vervangt de oude. Staat er bij een betaling ook "ja" in de kolom Vervallen, dan is die betaling
                na de eerdere export door de bank teruggeboekt of in RDS ongedaan gemaakt: draai haar terug.

                Bestanden (puntkomma als scheidingsteken, komma in bedragen, datums als jjjj-mm-dd):
                - overzicht.csv           verkocht, ontvangen, ingekocht, betaald en marge van de reizen met vertrek
                                          in de periode
                - inkoopfacturen.csv      goedgekeurde inkoopfacturen, een regel per factuurregel
                - betalingen.csv          overboekingen aan leveranciers, een regel per betaald termijn
                - directe-aankopen.csv    zelf betaald (creditcard, pin, contant), met de bon
                - verkoop.csv             verkoop per reis en per soort
                - ontvangsten.csv         betalingen van boekers (Mollie)
                - marge-per-reis.csv      per reis: verkocht, ingekocht en de marge (voor btw), voor de
                                          margeregeling voor reisbureaus
                - prijswijzigingen.csv    aanpassingen van inkoopprijzen, met de reden

                Aantal onderdelen: %d, waarvan correcties: %d
                """.formatted(bundle.from(), bundle.until(), bundle.createdAt().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm")),
                bundle.itemCount(), bundle.correctionCount());
    }

    // ---------------------------------------------------------------------------------------------------------------

    private static void add(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }

    private static String category(CostCategory category) {
        return category == null ? null : category.name().toLowerCase(Locale.ROOT);
    }

    /** Een veilige bestandsnaam: zonder accenten, alleen letters, cijfers, punt, streepje en liggend streepje. */
    static String safe(String value) {
        if (value == null || value.isBlank()) {
            return "onbekend";
        }
        String plain = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String clean = plain.replaceAll("[^A-Za-z0-9._-]+", "-").replaceAll("-{2,}", "-").replaceAll("^[-.]+|[-.]+$", "");
        clean = clean.length() > 60 ? clean.substring(0, 60) : clean;
        return clean.isEmpty() ? "onbekend" : clean;
    }

    private static String extension(String fileName, String contentType) {
        if (fileName != null) {
            int dot = fileName.lastIndexOf('.');
            if (dot >= 0 && dot < fileName.length() - 1) {
                String ext = fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
                if (ext.matches("[a-z0-9]{1,5}")) {
                    return "." + ext;
                }
            }
        }
        if (contentType == null) {
            return "";
        }
        return switch (contentType) {
            case "application/pdf" -> ".pdf";
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> "";
        };
    }

    private static String unique(Set<String> names, String name) {
        if (names.add(name)) {
            return name;
        }
        int dot = name.lastIndexOf('.');
        String base = dot > name.lastIndexOf('/') ? name.substring(0, dot) : name;
        String ext = dot > name.lastIndexOf('/') ? name.substring(dot) : "";
        for (int i = 2; ; i++) {
            String candidate = base + "-" + i + ext;
            if (names.add(candidate)) {
                return candidate;
            }
        }
    }
}
