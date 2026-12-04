package nl.puurkroatie.rds.purchase.service.impl;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.BookingActivity;
import nl.puurkroatie.rds.booking.entity.BookingLine;
import nl.puurkroatie.rds.booking.entity.BookingMolliePayment;
import nl.puurkroatie.rds.booking.repository.BookingMolliePaymentRepository;
import nl.puurkroatie.rds.common.ConflictException;
import nl.puurkroatie.rds.mollie.entity.MolliePayment;
import nl.puurkroatie.rds.mollie.entity.MolliePaymentStatus;
import nl.puurkroatie.rds.mollie.entity.MolliePaymentStatusEntry;
import nl.puurkroatie.rds.mollie.repository.MolliePaymentStatusEntryRepository;
import nl.puurkroatie.rds.mollie.service.CreatedByNameResolver;
import nl.puurkroatie.rds.purchase.dto.AccountingExportCreateDto;
import nl.puurkroatie.rds.purchase.dto.AccountingExportDto;
import nl.puurkroatie.rds.purchase.dto.AccountingExportPreviewDto;
import nl.puurkroatie.rds.purchase.entity.AccountingExport;
import nl.puurkroatie.rds.purchase.entity.AccountingExportItem;
import nl.puurkroatie.rds.purchase.entity.AccountingExportItemId;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.entity.BookingCostPriceChange;
import nl.puurkroatie.rds.purchase.entity.CostCategory;
import nl.puurkroatie.rds.purchase.entity.ExportItemType;
import nl.puurkroatie.rds.purchase.entity.PurchaseInvoice;
import nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceLine;
import nl.puurkroatie.rds.purchase.entity.PurchaseMethod;
import nl.puurkroatie.rds.purchase.entity.SupplierPayment;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentAllocation;
import nl.puurkroatie.rds.purchase.export.AccountingExporter;
import nl.puurkroatie.rds.purchase.export.ExportBundle;
import nl.puurkroatie.rds.purchase.repository.AccountingExportItemRepository;
import nl.puurkroatie.rds.purchase.repository.AccountingExportRepository;
import nl.puurkroatie.rds.purchase.repository.BookingCostPriceChangeRepository;
import nl.puurkroatie.rds.purchase.repository.PurchaseInvoiceLineRepository;
import nl.puurkroatie.rds.purchase.repository.PurchaseInvoiceRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentAllocationRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentRepository;
import nl.puurkroatie.rds.purchase.service.AccountingExportService;
import nl.puurkroatie.rds.purchase.service.PurchaseAccess;
import nl.puurkroatie.rds.purchase.service.PurchaseLock;
import nl.puurkroatie.rds.purchase.service.TripFigures;
import nl.puurkroatie.rds.purchase.service.TripFigures.Trip;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * De export naar de boekhouding (§13.4). Een onderdeel gaat mee als het in de periode valt en nog niet (in deze versie)
 * is geëxporteerd. Daarnaast gaan mee: wat al eerder was geëxporteerd en daarna is gewijzigd (een correctie), en wat
 * na de vorige export is vastgelegd met een datum vóór de periode (een late factuur of betaling). De periode van een
 * reis is die van haar vertrekdatum.
 */
@Service
@Transactional
public class AccountingExportServiceImpl implements AccountingExportService {

    private final AccountingExportRepository exportRepository;
    private final AccountingExportItemRepository itemRepository;
    private final PurchaseInvoiceRepository invoiceRepository;
    private final PurchaseInvoiceLineRepository invoiceLineRepository;
    private final SupplierPaymentRepository paymentRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;
    private final BookingCostPriceChangeRepository priceChangeRepository;
    private final BookingMolliePaymentRepository bookingMolliePaymentRepository;
    private final MolliePaymentStatusEntryRepository statusEntryRepository;
    private final TripFigures tripFigures;
    private final AccountingExporter exporter;
    private final PurchaseAccess access;
    private final Clock clock;
    private final CreatedByNameResolver names;
    private final PurchaseLock lock;

    public AccountingExportServiceImpl(AccountingExportRepository exportRepository,
                                       AccountingExportItemRepository itemRepository,
                                       PurchaseInvoiceRepository invoiceRepository,
                                       PurchaseInvoiceLineRepository invoiceLineRepository,
                                       SupplierPaymentRepository paymentRepository,
                                       SupplierPaymentAllocationRepository allocationRepository,
                                       BookingCostPriceChangeRepository priceChangeRepository,
                                       BookingMolliePaymentRepository bookingMolliePaymentRepository,
                                       MolliePaymentStatusEntryRepository statusEntryRepository,
                                       TripFigures tripFigures,
                                       AccountingExporter exporter,
                                       PurchaseAccess access,
                                       Clock clock,
                                       CreatedByNameResolver names,
                                       PurchaseLock lock) {
        this.exportRepository = exportRepository;
        this.itemRepository = itemRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoiceLineRepository = invoiceLineRepository;
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.priceChangeRepository = priceChangeRepository;
        this.bookingMolliePaymentRepository = bookingMolliePaymentRepository;
        this.statusEntryRepository = statusEntryRepository;
        this.tripFigures = tripFigures;
        this.exporter = exporter;
        this.access = access;
        this.clock = clock;
        this.names = names;
        this.lock = lock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccountingExportDto> findAll() {
        List<AccountingExportRepository.Summary> summaries = exportRepository.findSummaries(organization());
        Map<UUID, String> creators = names.resolve(summaries.stream().map(AccountingExportRepository.Summary::createdBy).toList());
        return summaries.stream()
                .map(e -> new AccountingExportDto(e.accountingExportId(), e.periodFrom(), e.periodUntil(), e.format(),
                        e.fileName(), e.itemCount(), e.correctionCount(), e.createdAt(), e.createdBy(),
                        creators.get(e.createdBy())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AccountingExportPreviewDto preview(LocalDate from, LocalDate until) {
        UUID organizationId = organization();
        LocalDate suggestedUntil = LocalDate.now(clock).withDayOfMonth(1).minusDays(1);
        LocalDate lastUntil = exportRepository.findLastPeriodUntil(organizationId);
        LocalDate suggestedFrom = lastUntil != null ? lastUntil.plusDays(1) : suggestedUntil.withDayOfMonth(1);
        if (suggestedFrom.isAfter(suggestedUntil)) {
            suggestedUntil = suggestedFrom.plusMonths(1).minusDays(1);
        }
        LocalDate periodFrom = from != null ? from : suggestedFrom;
        LocalDate periodUntil = until != null ? until : suggestedUntil;
        PurchaseReportServiceImpl.validate(periodFrom, periodUntil);

        List<Selected> selected = new Selection(organizationId, periodFrom, periodUntil).selected();
        List<AccountingExportPreviewDto.Part> parts = Stream.of(ExportItemType.values())
                .map(type -> new AccountingExportPreviewDto.Part(type.toValue(),
                        (int) selected.stream().filter(s -> s.type() == type && !s.correction()).count(),
                        (int) selected.stream().filter(s -> s.type() == type && s.correction()).count()))
                .toList();
        return new AccountingExportPreviewDto(periodFrom, periodUntil, suggestedFrom, suggestedUntil, parts,
                selected.size(), (int) selected.stream().filter(Selected::correction).count());
    }

    @Override
    public AccountingExportDto create(AccountingExportCreateDto dto) {
        UUID organizationId = organization();
        PurchaseReportServiceImpl.validate(dto.periodFrom(), dto.periodUntil());
        lock.lock(organizationId);              // twee exports tegelijk zouden dezelfde onderdelen bevatten
        Selection selection = new Selection(organizationId, dto.periodFrom(), dto.periodUntil());
        List<Selected> selected = selection.selected();
        if (selected.isEmpty()) {
            throw new ConflictException("Er is niets nieuws om te exporteren in deze periode");
        }
        ExportBundle bundle = selection.bundle(selected, LocalDateTime.now(clock));
        AccountingExporter.ExportFile file = exporter.write(bundle);
        AccountingExport export = exportRepository.save(new AccountingExport(dto.periodFrom(), dto.periodUntil(),
                exporter.format(), file.content(), file.fileName(), bundle.itemCount(), bundle.correctionCount()));
        itemRepository.saveAll(selected.stream()
                .map(s -> new AccountingExportItem(new AccountingExportItemId(export.getAccountingExportId(), s.type(), s.id()),
                        s.version(), s.correction(), s.withdrawn()))
                .toList());
        return new AccountingExportDto(export.getAccountingExportId(), export.getPeriodFrom(), export.getPeriodUntil(),
                export.getFormat(), export.getFileName(), export.getItemCount(), export.getCorrectionCount(),
                export.getCreatedAt(), export.getCreatedBy(),
                names.resolve(Stream.of(export.getCreatedBy()).toList()).get(export.getCreatedBy()));
    }

    @Override
    @Transactional(readOnly = true)
    public ExportDownload file(UUID id) {
        AccountingExport export = exportRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Accounting export not found with id: " + id));
        access.verifyVisible(export.getTenantOrganization(), "Accounting export", id);
        return new ExportDownload(export.getFile(), export.getFileName());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Kiezen wat erin gaat
    // ---------------------------------------------------------------------------------------------------------------

    /** Een onderdeel dat in aanmerking komt: soort, id, de datum die de periode bepaalt, en de versie. */
    private record Candidate(ExportItemType type, UUID id, LocalDate date, LocalDateTime created, LocalDateTime version) {
    }

    /** {@code withdrawn}: een eerder geëxporteerde betaling die niet meer betaald is (teruggeboekt of losgekoppeld). */
    private record Selected(ExportItemType type, UUID id, LocalDateTime version, boolean correction, boolean withdrawn) {

        Selected(ExportItemType type, UUID id, LocalDateTime version, boolean correction) {
            this(type, id, version, correction, false);
        }
    }

    /** Wat er voor één organisatie en periode in de export komt, en de gegevens om de export te maken. */
    private final class Selection {

        private final UUID organizationId;
        private final LocalDate from;
        private final LocalDate until;
        /** Per onderdeel hoe het in de laatste export zat. */
        private final Map<String, AccountingExportItemRepository.Exported> exported;
        private final LocalDateTime lastExportAt;
        private final Map<UUID, Trip> trips = new HashMap<>();
        private final Map<UUID, BookingCostPriceChange> priceChanges;
        private final Map<UUID, PaidReceipt> receipts;

        Selection(UUID organizationId, LocalDate from, LocalDate until) {
            this.organizationId = organizationId;
            this.from = from;
            this.until = until;
            List<AccountingExportItemRepository.Exported> exportedItems = itemRepository.findExported(organizationId);
            this.exported = exportedItems.stream()
                    .collect(Collectors.toMap(e -> key(e.itemType(), e.itemId()), Function.identity(),
                            (a, b) -> a.exportedAt().isAfter(b.exportedAt()) ? a : b));
            this.lastExportAt = exportRepository.findLastCreatedAt(organizationId);
            this.priceChanges = priceChangeRepository.findByOrganization(organizationId).stream()
                    .collect(Collectors.toMap(BookingCostPriceChange::getBookingCostPriceChangeId, Function.identity()));
            this.receipts = paidReceipts(organizationId);
            tripFigures.departingBetween(organizationId, from, until).forEach(t -> trips.put(t.booking().getBookingId(), t));
            Set<UUID> exportedBookings = exportedItems.stream()
                    .filter(e -> e.itemType() == ExportItemType.BOOKING && !trips.containsKey(e.itemId()))
                    .map(AccountingExportItemRepository.Exported::itemId)
                    .collect(Collectors.toSet());
            tripFigures.forBookings(organizationId, exportedBookings).forEach(t -> trips.put(t.booking().getBookingId(), t));
        }

        List<Selected> selected() {
            List<Candidate> candidates = new ArrayList<>();
            invoiceRepository.findApprovedVersions(organizationId).forEach(v -> candidates.add(new Candidate(
                    ExportItemType.PURCHASE_INVOICE, v.id(), v.date(), v.createdAt(), latest(v.createdAt(), v.modifiedAt()))));
            paymentRepository.findPaidVersions(organizationId).forEach(v -> candidates.add(new Candidate(
                    ExportItemType.SUPPLIER_PAYMENT, v.id(), v.date() != null ? v.date() : v.createdAt().toLocalDate(),
                    v.createdAt(), latest(v.createdAt(), v.modifiedAt()))));
            trips.values().forEach(t -> candidates.add(new Candidate(ExportItemType.BOOKING, t.booking().getBookingId(),
                    t.departure(), t.booking().getCreatedAt(), tripVersion(t))));
            receipts.values().forEach(r -> candidates.add(new Candidate(ExportItemType.BOOKER_PAYMENT,
                    r.payment().getMolliePaymentId(), r.paidAt().toLocalDate(), r.paidAt(), r.paidAt())));
            priceChanges.values().forEach(p -> candidates.add(new Candidate(ExportItemType.PRICE_CHANGE,
                    p.getBookingCostPriceChangeId(), p.getCreatedAt().toLocalDate(), p.getCreatedAt(),
                    latest(p.getCreatedAt(), p.getModifiedAt()))));
            List<Selected> result = new ArrayList<>(candidates.stream().map(this::select).filter(Objects::nonNull).toList());
            result.addAll(withdrawnPayments(candidates));
            return result;
        }

        /**
         * Betalingen die al geëxporteerd waren maar nu niet meer betaald zijn (de bank boekte ze terug, of een koppeling
         * met het afschrift is ongedaan gemaakt): de boekhouding moet ze terugdraaien. Ongeacht de periode.
         */
        private List<Selected> withdrawnPayments(List<Candidate> candidates) {
            Set<UUID> paid = candidates.stream()
                    .filter(c -> c.type() == ExportItemType.SUPPLIER_PAYMENT)
                    .map(Candidate::id)
                    .collect(Collectors.toSet());
            LocalDateTime now = LocalDateTime.now(clock);
            return exported.values().stream()
                    .filter(e -> e.itemType() == ExportItemType.SUPPLIER_PAYMENT && !e.withdrawn() && !paid.contains(e.itemId()))
                    .map(e -> new Selected(ExportItemType.SUPPLIER_PAYMENT, e.itemId(), now, true, true))
                    .toList();
        }

        private Selected select(Candidate c) {
            if (c.date() == null || c.date().isAfter(until)) {
                return null;
            }
            AccountingExportItemRepository.Exported last = exported.get(key(c.type(), c.id()));
            LocalDateTime before = last == null ? null : last.itemVersion();
            boolean changed = before != null && c.version().isAfter(before);
            if (!c.date().isBefore(from)) {
                return before == null || changed ? new Selected(c.type(), c.id(), c.version(), before != null) : null;
            }
            if (before != null) {
                return changed ? new Selected(c.type(), c.id(), c.version(), true) : null;
            }
            // Vóór de periode en nooit geëxporteerd: alleen als het na de vorige export is vastgelegd (te laat ingevoerd).
            boolean late = lastExportAt != null && c.type() != ExportItemType.BOOKING && c.created() != null
                    && c.created().isAfter(lastExportAt);
            return late ? new Selected(c.type(), c.id(), c.version(), false) : null;
        }

        ExportBundle bundle(List<Selected> selected, LocalDateTime now) {
            Map<ExportItemType, Map<UUID, Boolean>> byType = new EnumMap<>(ExportItemType.class);
            selected.forEach(s -> byType.computeIfAbsent(s.type(), k -> new HashMap<>()).put(s.id(), s.correction()));

            List<ExportBundle.Trip> tripRows = byType.getOrDefault(ExportItemType.BOOKING, Map.of()).entrySet().stream()
                    .map(e -> tripRow(trips.get(e.getKey()), e.getValue()))
                    .sorted(Comparator.comparing(ExportBundle.Trip::departure, Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList();
            List<Trip> periodTrips = trips.values().stream()
                    .filter(t -> t.departure() != null && !t.departure().isBefore(from) && !t.departure().isAfter(until))
                    .toList();
            BigDecimal sold = sum(periodTrips, Trip::sold);
            BigDecimal margin = sum(periodTrips, Trip::margin);
            ExportBundle.Period period = new ExportBundle.Period(periodTrips.size(), sold, sum(periodTrips, Trip::received),
                    sum(periodTrips, Trip::purchased), sum(periodTrips, Trip::paid), margin, TripFigures.percentage(margin, sold));

            return new ExportBundle(from, until, now,
                    invoiceRows(byType.getOrDefault(ExportItemType.PURCHASE_INVOICE, Map.of())),
                    paymentRows(byType.getOrDefault(ExportItemType.SUPPLIER_PAYMENT, Map.of()),
                            selected.stream().filter(Selected::withdrawn).map(Selected::id).collect(Collectors.toSet())),
                    tripRows,
                    byType.getOrDefault(ExportItemType.BOOKER_PAYMENT, Map.of()).entrySet().stream()
                            .map(e -> receiptRow(receipts.get(e.getKey()), e.getValue()))
                            .sorted(Comparator.comparing(ExportBundle.Receipt::date))
                            .toList(),
                    byType.getOrDefault(ExportItemType.PRICE_CHANGE, Map.of()).entrySet().stream()
                            .map(e -> priceChangeRow(priceChanges.get(e.getKey()), e.getValue()))
                            .sorted(Comparator.comparing(ExportBundle.PriceChange::changedAt))
                            .toList(),
                    period);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Regels voor de export
    // ---------------------------------------------------------------------------------------------------------------

    private List<ExportBundle.Invoice> invoiceRows(Map<UUID, Boolean> selected) {
        if (selected.isEmpty()) {
            return List.of();
        }
        return invoiceRepository.findAllById(selected.keySet()).stream()
                .sorted(Comparator.comparing(PurchaseInvoice::getInvoiceDate).thenComparing(PurchaseInvoice::getInvoiceNumber))
                .map(invoice -> new ExportBundle.Invoice(invoice.getInvoiceNumber(), invoice.getInvoiceDate(),
                        invoice.getDueDate(), invoice.getSupplier().getName(), invoice.getSupplier().getIban(),
                        invoice.getTotalAmount(), invoice.getFileName(), invoice.getFileContentType(), invoice.getFile(),
                        invoiceLineRepository.findByInvoiceId(invoice.getPurchaseInvoiceId()).stream()
                                .map(this::invoiceLine)
                                .toList(),
                        selected.get(invoice.getPurchaseInvoiceId())))
                .toList();
    }

    private ExportBundle.InvoiceLine invoiceLine(PurchaseInvoiceLine line) {
        BookingCost cost = line.getBookingCost();
        return new ExportBundle.InvoiceLine(line.getDescription(), line.getAmount(),
                cost == null ? null : cost.getCategory(), bookingNumber(cost));
    }

    private List<ExportBundle.Payment> paymentRows(Map<UUID, Boolean> selected, Set<UUID> withdrawn) {
        if (selected.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<SupplierPaymentAllocation>> allocations = allocationRepository.findBySupplierPaymentIds(selected.keySet())
                .stream()
                .collect(Collectors.groupingBy(a -> a.getSupplierPayment().getSupplierPaymentId()));
        List<BookingCost> costs = allocations.values().stream().flatMap(List::stream)
                .map(a -> a.getInstallment().getBookingCost()).distinct().toList();
        Map<UUID, Set<String>> invoiceNumbers = new HashMap<>();
        if (!costs.isEmpty()) {
            invoiceLineRepository.findApprovedForCosts(costs.stream().map(BookingCost::getBookingCostId).toList())
                    .forEach(l -> invoiceNumbers.computeIfAbsent(l.getBookingCost().getBookingCostId(), k -> new LinkedHashSet<>())
                            .add(l.getPurchaseInvoice().getInvoiceNumber()));
        }
        return paymentRepository.findWithSupplier(selected.keySet()).stream()
                .sorted(Comparator.comparing(SupplierPayment::getPaymentDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(p -> {
                    List<SupplierPaymentAllocation> parts = allocations.getOrDefault(p.getSupplierPaymentId(), List.of());
                    boolean direct = parts.stream().anyMatch(a ->
                            a.getInstallment().getBookingCost().getPurchaseMethod() == PurchaseMethod.DIRECT);
                    String supplierName = p.getSupplier() != null ? p.getSupplier().getName()
                            : parts.stream().map(a -> a.getInstallment().getBookingCost().getDescription()).findFirst().orElse(null);
                    List<String> numbers = parts.stream()
                            .flatMap(a -> invoiceNumbers.getOrDefault(a.getInstallment().getBookingCost().getBookingCostId(),
                                    Set.of()).stream())
                            .distinct().toList();
                    return new ExportBundle.Payment(p.getPaymentDate(), supplierName,
                            p.getIbanSnapshot() != null ? p.getIbanSnapshot() : p.getSupplier() == null ? null : p.getSupplier().getIban(),
                            p.getAmount(), p.getPaymentMethod().toValue(), p.getEndToEndId(), p.getRemittanceInfo(),
                            p.getNote(), direct, p.getReceiptFileName(), p.getReceiptContentType(), p.getReceiptFile(),
                            parts.stream().map(a -> new ExportBundle.Allocation(bookingNumber(a.getInstallment().getBookingCost()),
                                    a.getInstallment().getBookingCost().getDescription(),
                                    a.getInstallment().getBookingCost().getCategory(),
                                    a.getInstallment().getKind().toValue(), a.getAmount())).toList(),
                            numbers, selected.get(p.getSupplierPaymentId()), withdrawn.contains(p.getSupplierPaymentId()));
                })
                .toList();
    }

    private static ExportBundle.Trip tripRow(Trip trip, boolean correction) {
        Map<CostCategory, BigDecimal> sales = new EnumMap<>(CostCategory.class);
        Booking booking = trip.booking();
        if (booking.getBookingLines() != null) {
            booking.getBookingLines().stream().map(BookingLine::getPrice).filter(Objects::nonNull)
                    .forEach(price -> sales.merge(CostCategory.ACCOMMODATIE, price, BigDecimal::add));
        }
        if (booking.getBookingActivities() != null) {
            for (BookingActivity activity : booking.getBookingActivities()) {
                if (activity.getTotalPrice() != null) {
                    sales.merge(CostCategory.valueOf(activity.getActivity().getActivityType().name()),
                            activity.getTotalPrice(), BigDecimal::add);
                }
            }
        }
        return new ExportBundle.Trip(booking.getBookingNumber(), trip.bookerName(), trip.departure(), trip.returnDate(),
                sales, trip.sold(), trip.received(), trip.purchased(), trip.paid(), trip.margin(),
                TripFigures.percentage(trip.margin(), trip.sold()), correction);
    }

    private static ExportBundle.Receipt receiptRow(PaidReceipt receipt, boolean correction) {
        MolliePayment payment = receipt.payment();
        return new ExportBundle.Receipt(receipt.paidAt().toLocalDate(), receipt.bookingNumber(), payment.getAmount(),
                payment.getMolliePaymentExternalId(), payment.getMethod() == null ? null : payment.getMethod().toString(),
                payment.getDescription(), correction);
    }

    private static ExportBundle.PriceChange priceChangeRow(BookingCostPriceChange change, boolean correction) {
        BookingCost cost = change.getBookingCost();
        return new ExportBundle.PriceChange(change.getCreatedAt(), bookingNumber(cost), cost.getDescription(),
                cost.getSupplier() == null ? null : cost.getSupplier().getName(), change.getOldPrice(), change.getNewPrice(),
                change.getReason().toValue(),
                change.getPurchaseInvoice() == null ? null : change.getPurchaseInvoice().getInvoiceNumber(),
                change.isAutomatic(), correction);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hulp
    // ---------------------------------------------------------------------------------------------------------------

    /** Een betaalde Mollie-betaling van een boeker, met de boeking en wanneer ze betaald is. */
    private record PaidReceipt(MolliePayment payment, String bookingNumber, LocalDateTime paidAt) {
    }

    /** Betalingen van boekers waarvan de huidige status "betaald" is; de datum is die van de eerste betaald-status. */
    private Map<UUID, PaidReceipt> paidReceipts(UUID organizationId) {
        List<BookingMolliePayment> links = bookingMolliePaymentRepository.findByBookingTenantOrganization(organizationId);
        if (links.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<MolliePaymentStatusEntry>> entries = statusEntryRepository
                .findByMolliePaymentMolliePaymentIdIn(links.stream().map(l -> l.getMolliePayment().getMolliePaymentId()).toList())
                .stream()
                .collect(Collectors.groupingBy(e -> e.getMolliePayment().getMolliePaymentId()));
        Map<UUID, PaidReceipt> result = new HashMap<>();
        for (BookingMolliePayment link : links) {
            MolliePayment payment = link.getMolliePayment();
            List<MolliePaymentStatusEntry> history = entries.getOrDefault(payment.getMolliePaymentId(), List.of()).stream()
                    .sorted(Comparator.comparing(MolliePaymentStatusEntry::getCreatedAt, Comparator.nullsFirst(Comparator.naturalOrder())))
                    .toList();
            if (history.isEmpty() || history.get(history.size() - 1).getStatus() != MolliePaymentStatus.PAID) {
                continue;
            }
            LocalDateTime paidAt = history.stream().filter(e -> e.getStatus() == MolliePaymentStatus.PAID)
                    .map(MolliePaymentStatusEntry::getCreatedAt).filter(Objects::nonNull).findFirst().orElse(null);
            if (paidAt != null) {
                result.put(payment.getMolliePaymentId(), new PaidReceipt(payment, link.getBooking().getBookingNumber(), paidAt));
            }
        }
        return result;
    }

    /** De versie van een reis: de laatste wijziging aan de boeking, haar regels, activiteiten of inkoopposten. */
    private static LocalDateTime tripVersion(Trip trip) {
        Booking booking = trip.booking();
        Stream<LocalDateTime> times = Stream.of(booking.getCreatedAt(), booking.getModifiedAt());
        if (booking.getBookingLines() != null) {
            times = Stream.concat(times, booking.getBookingLines().stream()
                    .flatMap(l -> Stream.of(l.getCreatedAt(), l.getModifiedAt())));
        }
        if (booking.getBookingActivities() != null) {
            times = Stream.concat(times, booking.getBookingActivities().stream()
                    .flatMap(a -> Stream.of(a.getCreatedAt(), a.getModifiedAt())));
        }
        times = Stream.concat(times, trip.costs().stream()
                .flatMap(c -> Stream.of(c.cost().getCreatedAt(), c.cost().getModifiedAt())));
        return times.filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(LocalDateTime.MIN);
    }

    private static LocalDateTime latest(LocalDateTime created, LocalDateTime modified) {
        return modified != null && modified.isAfter(created) ? modified : created;
    }

    private static String bookingNumber(BookingCost cost) {
        return cost == null || cost.getBooking() == null ? null : cost.getBooking().getBookingNumber();
    }

    private static String key(ExportItemType type, UUID id) {
        return type.name() + ":" + id;
    }

    private static BigDecimal sum(Collection<Trip> trips, Function<Trip, BigDecimal> value) {
        return trips.stream().map(value).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static UUID organization() {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new AccessDeniedException("Een export hoort bij een organisatie");
        }
        return organizationId;
    }
}
