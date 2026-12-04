package nl.puurkroatie.rds.purchase.service.impl;

import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.entity.Supplier;
import nl.puurkroatie.rds.purchase.dto.PeriodReportDto;
import nl.puurkroatie.rds.purchase.dto.SupplierReportDto;
import nl.puurkroatie.rds.purchase.entity.BookingCostPriceChange;
import nl.puurkroatie.rds.purchase.entity.PriceChangeReason;
import nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceLine;
import nl.puurkroatie.rds.purchase.entity.PurchaseMethod;
import nl.puurkroatie.rds.purchase.repository.BookingCostRepository;
import nl.puurkroatie.rds.purchase.repository.PurchaseInvoiceLineRepository;
import nl.puurkroatie.rds.purchase.service.CostState;
import nl.puurkroatie.rds.purchase.service.PurchaseLedger;
import nl.puurkroatie.rds.purchase.service.PurchaseReportService;
import nl.puurkroatie.rds.purchase.service.TripFigures;
import nl.puurkroatie.rds.purchase.service.TripFigures.Trip;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class PurchaseReportServiceImpl implements PurchaseReportService {

    /** Langer dan dit wordt een rapport traag en onoverzichtelijk. */
    private static final int MAX_DAYS = 400;

    private final TripFigures tripFigures;
    private final BookingCostRepository bookingCostRepository;
    private final PurchaseInvoiceLineRepository invoiceLineRepository;
    private final PurchaseLedger ledger;
    private final Clock clock;

    public PurchaseReportServiceImpl(TripFigures tripFigures,
                                     BookingCostRepository bookingCostRepository,
                                     PurchaseInvoiceLineRepository invoiceLineRepository,
                                     PurchaseLedger ledger,
                                     Clock clock) {
        this.tripFigures = tripFigures;
        this.bookingCostRepository = bookingCostRepository;
        this.invoiceLineRepository = invoiceLineRepository;
        this.ledger = ledger;
        this.clock = clock;
    }

    @Override
    public SupplierReportDto bySupplier(LocalDate from, LocalDate until) {
        UUID organizationId = organization();
        validate(from, until);
        LocalDate today = LocalDate.now(clock);
        List<CostState> costs = new ArrayList<>();
        tripFigures.departingBetween(organizationId, from, until).forEach(t -> costs.addAll(t.costs()));
        costs.addAll(ledger.load(bookingCostRepository.findGeneralCreatedBetween(organizationId, from.atStartOfDay(),
                until.plusDays(1).atStartOfDay())));
        List<CostState> withSupplier = costs.stream()
                .filter(s -> s.cost().getSupplier() != null && s.cost().getPurchaseMethod() != PurchaseMethod.NONE)
                .toList();

        Map<UUID, BigDecimal> invoiced = withSupplier.isEmpty() ? Map.of()
                : invoiceLineRepository.findApprovedForCosts(withSupplier.stream().map(s -> s.cost().getBookingCostId()).toList())
                .stream()
                .collect(Collectors.groupingBy(l -> l.getBookingCost().getBookingCostId(),
                        Collectors.reducing(BigDecimal.ZERO, PurchaseInvoiceLine::getAmount, BigDecimal::add)));

        Map<Supplier, List<CostState>> perSupplier = withSupplier.stream()
                .collect(Collectors.groupingBy(s -> s.cost().getSupplier(), LinkedHashMap::new, Collectors.toList()));
        List<SupplierReportDto.Row> rows = perSupplier.entrySet().stream()
                .map(e -> row(e.getKey().getSupplierId(), e.getKey().getName(), e.getValue(), invoiced, today))
                .sorted(Comparator.comparing(SupplierReportDto.Row::supplierName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new SupplierReportDto(from, until, rows, row(null, null, withSupplier, invoiced, today));
    }

    private static SupplierReportDto.Row row(UUID supplierId, String name, List<CostState> costs,
                                             Map<UUID, BigDecimal> invoiced, LocalDate today) {
        List<BookingCostPriceChange> adjustments = costs.stream()
                .flatMap(s -> s.priceChanges().stream())
                .filter(p -> p.getReason() == PriceChangeReason.INVOICE)
                .toList();
        return new SupplierReportDto.Row(supplierId, name, costs.size(),
                sum(costs, s -> s.cost().getPurchasePrice()),
                sum(costs, s -> invoiced.getOrDefault(s.cost().getBookingCostId(), BigDecimal.ZERO)),
                sum(costs, CostState::paid), sum(costs, CostState::open), sum(costs, s -> s.overdue(today)),
                adjustments.size(),
                adjustments.stream().map(p -> p.getNewPrice().subtract(p.getOldPrice())).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Override
    public PeriodReportDto byPeriod(LocalDate from, LocalDate until) {
        UUID organizationId = organization();
        validate(from, until);
        List<Trip> trips = tripFigures.departingBetween(organizationId, from, until);
        List<PeriodReportDto.Trip> rows = trips.stream()
                .map(t -> new PeriodReportDto.Trip(t.booking().getBookingId(), t.booking().getBookingNumber(),
                        t.bookerName(), t.departure(), t.returnDate(), t.sold(), t.received(), t.purchased(), t.paid(),
                        t.margin(), TripFigures.percentage(t.margin(), t.sold())))
                .toList();
        BigDecimal sold = trips.stream().map(Trip::sold).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal margin = trips.stream().map(Trip::margin).reduce(BigDecimal.ZERO, BigDecimal::add);
        PeriodReportDto.Figures total = new PeriodReportDto.Figures(trips.size(), sold,
                trips.stream().map(Trip::received).reduce(BigDecimal.ZERO, BigDecimal::add),
                trips.stream().map(Trip::purchased).reduce(BigDecimal.ZERO, BigDecimal::add),
                trips.stream().map(Trip::paid).reduce(BigDecimal.ZERO, BigDecimal::add),
                margin, TripFigures.percentage(margin, sold));
        return new PeriodReportDto(from, until, total, rows);
    }

    static void validate(LocalDate from, LocalDate until) {
        if (from == null || until == null) {
            throw new IllegalArgumentException("Kies een periode: van en tot en met");
        }
        if (until.isBefore(from)) {
            throw new IllegalArgumentException("Het einde van de periode ligt vóór het begin");
        }
        if (from.plusDays(MAX_DAYS).isBefore(until)) {
            throw new IllegalArgumentException("Kies een periode van hooguit een jaar");
        }
    }

    private static UUID organization() {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new AccessDeniedException("Een rapportage hoort bij een organisatie");
        }
        return organizationId;
    }

    private static BigDecimal sum(List<CostState> costs, Function<CostState, BigDecimal> value) {
        return costs.stream().map(value).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
