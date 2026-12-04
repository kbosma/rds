package nl.puurkroatie.rds.purchase.export;

import nl.puurkroatie.rds.purchase.entity.CostCategory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Alles wat in één export naar de boekhouding gaat (§13.4), los van hoe het wordt weggeschreven. Elk onderdeel weet of
 * het een correctie is: het zat al in een eerdere export en is daarna gewijzigd.
 */
public record ExportBundle(LocalDate from, LocalDate until, LocalDateTime createdAt, List<Invoice> invoices,
                           List<Payment> payments, List<Trip> trips, List<Receipt> receipts,
                           List<PriceChange> priceChanges, Period period) {

    public record Invoice(String invoiceNumber, LocalDate invoiceDate, LocalDate dueDate, String supplierName,
                          String supplierIban, BigDecimal totalAmount, String fileName, String contentType, byte[] file,
                          List<InvoiceLine> lines, boolean correction) {
    }

    public record InvoiceLine(String description, BigDecimal amount, CostCategory category, String bookingNumber) {
    }

    /**
     * Een betaling aan een leverancier.
     *
     * @param direct direct gekocht (creditcard, pin, contant, ...) in plaats van op rekening
     */
    public record Payment(LocalDate paymentDate, String supplierName, String iban, BigDecimal amount, String method,
                          String endToEndId, String remittanceInfo, String note, boolean direct, String receiptFileName,
                          String receiptContentType, byte[] receipt, List<Allocation> allocations,
                          List<String> invoiceNumbers, boolean correction, boolean withdrawn) {
    }

    public record Allocation(String bookingNumber, String description, CostCategory category, String installmentKind,
                             BigDecimal amount) {
    }

    public record Trip(String bookingNumber, String bookerName, LocalDate departure, LocalDate returnDate,
                       Map<CostCategory, BigDecimal> salesPerCategory, BigDecimal sold, BigDecimal received,
                       BigDecimal purchased, BigDecimal paid, BigDecimal margin, BigDecimal marginPercentage,
                       boolean correction) {
    }

    public record Receipt(LocalDate date, String bookingNumber, BigDecimal amount, String mollieId, String method,
                          String description, boolean correction) {
    }

    public record PriceChange(LocalDateTime changedAt, String bookingNumber, String costDescription, String supplierName,
                              BigDecimal oldPrice, BigDecimal newPrice, String reason, String invoiceNumber,
                              boolean automatic, boolean correction) {
    }

    /** Het periodeoverzicht (§12.3) over de reizen met vertrek in de periode. */
    public record Period(int bookingCount, BigDecimal sold, BigDecimal received, BigDecimal purchased, BigDecimal paid,
                         BigDecimal margin, BigDecimal marginPercentage) {
    }

    public int itemCount() {
        return invoices.size() + payments.size() + trips.size() + receipts.size() + priceChanges.size();
    }

    public int correctionCount() {
        return (int) (invoices.stream().filter(Invoice::correction).count()
                + payments.stream().filter(Payment::correction).count()
                + trips.stream().filter(Trip::correction).count()
                + receipts.stream().filter(Receipt::correction).count()
                + priceChanges.stream().filter(PriceChange::correction).count());
    }
}
