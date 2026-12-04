package nl.puurkroatie.rds.purchase.service.impl;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.BookingLine;
import nl.puurkroatie.rds.booking.entity.Supplier;
import nl.puurkroatie.rds.booking.entity.Traveler;
import nl.puurkroatie.rds.booking.repository.BookingLineRepository;
import nl.puurkroatie.rds.booking.repository.SupplierRepository;
import nl.puurkroatie.rds.booking.repository.TravelerRepository;
import nl.puurkroatie.rds.common.ConflictException;
import nl.puurkroatie.rds.purchase.dto.BookingCostCreateDto;
import nl.puurkroatie.rds.purchase.dto.InvoiceCostCheckDto;
import nl.puurkroatie.rds.purchase.dto.InvoiceNewCostDto;
import nl.puurkroatie.rds.purchase.dto.OpenCostDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseInvoiceDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseInvoiceLineDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseInvoiceLineSaveDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseInvoiceListItemDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseInvoiceSaveDto;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.entity.BookingCostInstallment;
import nl.puurkroatie.rds.purchase.entity.BookingCostPriceChange;
import nl.puurkroatie.rds.purchase.entity.CostCategory;
import nl.puurkroatie.rds.purchase.entity.InstallmentKind;
import nl.puurkroatie.rds.purchase.entity.InvoiceLineMatch;
import nl.puurkroatie.rds.purchase.entity.PurchaseInvoice;
import nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceLine;
import nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceStatus;
import nl.puurkroatie.rds.purchase.entity.PurchaseMethod;
import nl.puurkroatie.rds.purchase.repository.BookingCostInstallmentRepository;
import nl.puurkroatie.rds.purchase.repository.BookingCostRepository;
import nl.puurkroatie.rds.purchase.repository.PurchaseInvoiceLineRepository;
import nl.puurkroatie.rds.purchase.repository.PurchaseInvoiceRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentAllocationRepository;
import nl.puurkroatie.rds.purchase.service.BookingCostService;
import nl.puurkroatie.rds.purchase.service.CostPlanner;
import nl.puurkroatie.rds.purchase.service.CostState;
import nl.puurkroatie.rds.purchase.service.FourEyes;
import nl.puurkroatie.rds.purchase.service.InstallmentState;
import nl.puurkroatie.rds.purchase.service.InvoiceTolerance;
import nl.puurkroatie.rds.purchase.service.OpenCostMatcher;
import nl.puurkroatie.rds.purchase.service.PurchaseAccess;
import nl.puurkroatie.rds.purchase.service.PurchaseInvoiceService;
import nl.puurkroatie.rds.purchase.service.PurchaseLedger;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@Transactional
public class PurchaseInvoiceServiceImpl implements PurchaseInvoiceService {

    static final String APPROVE_AUTHORITY = "PURCHASE_INVOICE_APPROVE";
    private static final Set<String> FILE_TYPES = Set.of("application/pdf", "image/jpeg", "image/png", "image/webp");
    private static final int MAX_OPEN_COSTS = 300;

    private final PurchaseInvoiceRepository invoiceRepository;
    private final PurchaseInvoiceLineRepository lineRepository;
    private final BookingCostRepository bookingCostRepository;
    private final BookingCostInstallmentRepository installmentRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;
    private final SupplierRepository supplierRepository;
    private final TravelerRepository travelerRepository;
    private final BookingLineRepository bookingLineRepository;
    private final BookingCostService bookingCostService;
    private final CostPlanner planner;
    private final PurchaseLedger ledger;
    private final PurchaseAccess access;
    private final FourEyes fourEyes;
    private final Clock clock;

    public PurchaseInvoiceServiceImpl(PurchaseInvoiceRepository invoiceRepository,
                                      PurchaseInvoiceLineRepository lineRepository,
                                      BookingCostRepository bookingCostRepository,
                                      BookingCostInstallmentRepository installmentRepository,
                                      SupplierPaymentAllocationRepository allocationRepository,
                                      SupplierRepository supplierRepository,
                                      TravelerRepository travelerRepository,
                                      BookingLineRepository bookingLineRepository,
                                      BookingCostService bookingCostService,
                                      CostPlanner planner,
                                      PurchaseLedger ledger,
                                      PurchaseAccess access,
                                      FourEyes fourEyes,
                                      Clock clock) {
        this.invoiceRepository = invoiceRepository;
        this.lineRepository = lineRepository;
        this.bookingCostRepository = bookingCostRepository;
        this.installmentRepository = installmentRepository;
        this.allocationRepository = allocationRepository;
        this.supplierRepository = supplierRepository;
        this.travelerRepository = travelerRepository;
        this.bookingLineRepository = bookingLineRepository;
        this.bookingCostService = bookingCostService;
        this.planner = planner;
        this.ledger = ledger;
        this.access = access;
        this.fourEyes = fourEyes;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PurchaseInvoiceListItemDto> findAll(PurchaseInvoiceStatus status) {
        List<PurchaseInvoiceRepository.Summary> summaries = access.isAdmin()
                ? invoiceRepository.findAllSummaries()
                : invoiceRepository.findSummaries(TenantContext.getOrganizationId());
        return summaries.stream()
                .filter(s -> status == null || s.status() == status)
                .map(s -> new PurchaseInvoiceListItemDto(s.purchaseInvoiceId(), s.supplierId(), s.supplierName(),
                        s.invoiceNumber(), s.invoiceDate(), s.dueDate(), s.totalAmount(), s.status(), s.fileName(),
                        s.createdAt(), s.createdBy()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PurchaseInvoiceDto findById(UUID id) {
        PurchaseInvoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Purchase invoice not found with id: " + id));
        access.verifyVisible(invoice.getTenantOrganization(), "Purchase invoice", id);
        return toDto(invoice);
    }

    @Override
    public PurchaseInvoiceDto create(PurchaseInvoiceSaveDto dto) {
        Supplier supplier = ownSupplier(dto.supplierId());
        String number = dto.invoiceNumber().strip();
        verifyUniqueNumber(supplier, number, PurchaseInvoiceLineRepository.NONE);
        PurchaseInvoice invoice = invoiceRepository.save(new PurchaseInvoice(supplier, number, dto.invoiceDate(),
                dto.dueDate(), dto.totalAmount()));
        saveLines(invoice, dto.lines(), Map.of());
        return toDto(invoice);
    }

    @Override
    public PurchaseInvoiceDto update(UUID id, PurchaseInvoiceSaveDto dto) {
        PurchaseInvoice existing = editableInvoice(id);
        requireNotApproved(existing);
        Supplier supplier = ownSupplier(dto.supplierId());
        String number = dto.invoiceNumber().strip();
        verifyUniqueNumber(supplier, number, id);

        List<PurchaseInvoiceLine> oldLines = lineRepository.findByInvoiceId(id);
        Map<UUID, InvoiceLineMatch> previousMatches = new LinkedHashMap<>();
        oldLines.stream().filter(l -> l.getBookingCost() != null)
                .forEach(l -> previousMatches.merge(l.getBookingCost().getBookingCostId(), l.getMatchedBy(),
                        (a, b) -> a == InvoiceLineMatch.NEW_COST ? a : b));
        lineRepository.deleteAll(oldLines);
        lineRepository.flush();

        PurchaseInvoice invoice = invoiceRepository.save(existing.withHeader(supplier, number, dto.invoiceDate(),
                dto.dueDate(), dto.totalAmount()));
        Set<UUID> kept = saveLines(invoice, dto.lines(), previousMatches);
        removeOrphanedNewCosts(previousMatches, kept);
        return toDto(invoice);
    }

    @Override
    public void delete(UUID id) {
        PurchaseInvoice invoice = editableInvoice(id);
        requireNotApproved(invoice);
        List<PurchaseInvoiceLine> lines = lineRepository.findByInvoiceId(id);
        Map<UUID, InvoiceLineMatch> matches = new LinkedHashMap<>();
        lines.stream().filter(l -> l.getMatchedBy() == InvoiceLineMatch.NEW_COST)
                .forEach(l -> matches.put(l.getBookingCost().getBookingCostId(), InvoiceLineMatch.NEW_COST));
        lineRepository.deleteAll(lines);
        invoiceRepository.delete(invoice);
        invoiceRepository.flush();
        removeOrphanedNewCosts(matches, Set.of());
    }

    @Override
    public PurchaseInvoiceDto attachFile(UUID id, InvoiceFile file) {
        PurchaseInvoice invoice = editableInvoice(id);
        requireNotApproved(invoice);
        if (file.content() == null || file.content().length == 0) {
            throw new IllegalArgumentException("Het bestand is leeg");
        }
        if (file.contentType() == null || !FILE_TYPES.contains(file.contentType())) {
            throw new IllegalArgumentException("Een factuur is een pdf of een afbeelding (jpg, png, webp)");
        }
        String fileName = file.fileName() == null || file.fileName().isBlank() ? "factuur" : file.fileName().strip();
        return toDto(invoiceRepository.save(invoice.withFile(file.content(), fileName, file.contentType())));
    }

    @Override
    @Transactional(readOnly = true)
    public InvoiceFile file(UUID id) {
        PurchaseInvoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Purchase invoice not found with id: " + id));
        access.verifyVisible(invoice.getTenantOrganization(), "Purchase invoice", id);
        if (!invoice.hasFile()) {
            throw new EntityNotFoundException("No file for purchase invoice " + id);
        }
        return new InvoiceFile(invoice.getFile(), invoice.getFileName(), invoice.getFileContentType());
    }

    @Override
    public PurchaseInvoiceDto submit(UUID id) {
        PurchaseInvoice invoice = editableInvoice(id);
        if (invoice.getStatus() != PurchaseInvoiceStatus.RECEIVED) {
            throw new ConflictException("Alleen een factuur in invoer kan klaar voor goedkeuring");
        }
        List<PurchaseInvoiceLine> lines = lineRepository.findByInvoiceId(id);
        verifyComplete(invoice, lines);
        return toDto(invoiceRepository.save(invoice.submitted(LocalDateTime.now(clock), TenantContext.getAccountId())));
    }

    @Override
    public PurchaseInvoiceDto approve(UUID id) {
        PurchaseInvoice invoice = editableInvoice(id);
        if (invoice.getStatus() != PurchaseInvoiceStatus.READY) {
            throw new ConflictException("Alleen een factuur die klaar is voor goedkeuring kan worden goedgekeurd");
        }
        List<PurchaseInvoiceLine> lines = lineRepository.findByInvoiceId(id);
        verifyComplete(invoice, lines);
        List<InvoiceCostCheckDto> checks = checks(invoice, lines);
        if (needsReview(checks) && fourEyes.multipleApprovers(APPROVE_AUTHORITY)) {
            fourEyes.requireOtherPerson(invoice.enteredBy(), "een factuur met een afwijking of een regel zonder afspraak");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        UUID me = TenantContext.getAccountId();
        for (InvoiceCostCheckDto check : checks) {
            BookingCost cost = bookingCostRepository.findById(check.bookingCostId())
                    .orElseThrow(() -> new EntityNotFoundException("Booking cost not found with id: " + check.bookingCostId()));
            if (!cost.isConfirmed()) {
                // Een post die nog niet bevestigd was (of vanuit deze factuur gemaakt is): de factuur is de bevestiging.
                cost = planner.confirm(cost, planner.coverage(cost).warning());
            }
            if (check.finalInvoice() && check.difference().signum() != 0) {
                BigDecimal newPrice = check.invoicedBefore().add(check.invoicedNow());
                cost = planner.changePrice(cost, BookingCostPriceChange.onInvoice(cost, cost.getPurchasePrice(),
                        newPrice, invoice, !check.aboveTolerance()));
            }
            release(cost, check.finalInvoice(), check.invoicedNow(), invoice.getInvoiceDate(), now, me);
        }
        return toDto(invoiceRepository.save(invoice.approved(now, me)));
    }

    @Override
    public PurchaseInvoiceDto reject(UUID id, String reason) {
        PurchaseInvoice invoice = editableInvoice(id);
        if (invoice.getStatus() != PurchaseInvoiceStatus.READY && invoice.getStatus() != PurchaseInvoiceStatus.RECEIVED) {
            throw new ConflictException("Deze factuur is al goedgekeurd of afgekeurd");
        }
        String cleanReason = reason == null || reason.isBlank() ? null : reason.strip();
        return toDto(invoiceRepository.save(invoice.rejected(LocalDateTime.now(clock), TenantContext.getAccountId(),
                cleanReason)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OpenCostDto> openCosts(UUID supplierId, LocalDate from, LocalDate until, String query,
                                       boolean otherSuppliers, UUID invoiceId) {
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new EntityNotFoundException("Supplier not found with id: " + supplierId));
        access.verifyVisible(supplier.getTenantOrganization(), "Supplier", supplierId);

        List<BookingCost> costs = bookingCostRepository.findOnAccount(supplier.getTenantOrganization(), supplierId,
                otherSuppliers);
        if (costs.isEmpty()) {
            return List.of();
        }
        List<UUID> costIds = costs.stream().map(BookingCost::getBookingCostId).toList();
        Map<UUID, List<PurchaseInvoiceLine>> invoiced = lineRepository.findOtherLinesForCosts(costIds,
                invoiceId != null ? invoiceId : PurchaseInvoiceLineRepository.NONE).stream()
                .collect(Collectors.groupingBy(l -> l.getBookingCost().getBookingCostId()));
        Set<UUID> bookingIds = costs.stream().map(BookingCost::getBooking).filter(Objects::nonNull)
                .map(Booking::getBookingId).collect(Collectors.toSet());
        Map<UUID, List<Traveler>> travelers = bookingIds.isEmpty() ? Map.of()
                : travelerRepository.findByBookingIds(bookingIds).stream()
                .collect(Collectors.groupingBy(t -> t.getBooking().getBookingId()));
        Map<UUID, List<BookingLine>> stays = bookingIds.isEmpty() ? Map.of()
                : bookingLineRepository.findByBookingBookingIdIn(bookingIds).stream()
                .collect(Collectors.groupingBy(l -> l.getBooking().getBookingId()));
        String cleanQuery = query == null || query.isBlank() ? null : query.strip();

        List<OpenCostDto> result = new ArrayList<>();
        for (BookingCost cost : costs) {
            List<PurchaseInvoiceLine> lines = invoiced.getOrDefault(cost.getBookingCostId(), List.of());
            if (lines.stream().anyMatch(l -> !l.isPartial())) {
                continue; // al op een laatste factuur
            }
            BigDecimal already = sum(lines.stream().map(PurchaseInvoiceLine::getAmount));
            BigDecimal toInvoice = cost.getPurchasePrice().subtract(already);
            OpenCostDto dto = openCost(cost, already, toInvoice, travelers, stays);
            if (cleanQuery == null ? inPeriod(dto, from, until) : OpenCostMatcher.matches(cleanQuery, candidate(cost, dto))) {
                result.add(dto);
            }
        }
        return result.stream()
                .sorted(Comparator.comparing(OpenCostDto::fromDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(OpenCostDto::bookingNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(MAX_OPEN_COSTS)
                .toList();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Regels opslaan
    // ---------------------------------------------------------------------------------------------------------------

    /** Slaat de regels op; geeft de gekoppelde inkoopposten terug. */
    private Set<UUID> saveLines(PurchaseInvoice invoice, List<PurchaseInvoiceLineSaveDto> lines,
                                Map<UUID, InvoiceLineMatch> previousMatches) {
        Set<UUID> linked = new HashSet<>();
        int sequence = 1;
        for (PurchaseInvoiceLineSaveDto line : lines) {
            if (line.bookingCostId() != null && line.newCost() != null) {
                throw new IllegalArgumentException("Een factuurregel hoort bij een bestaande inkooppost óf maakt een nieuwe");
            }
            BookingCost cost = null;
            InvoiceLineMatch match = null;
            if (line.bookingCostId() != null) {
                cost = bookingCostRepository.findById(line.bookingCostId())
                        .orElseThrow(() -> new EntityNotFoundException("Booking cost not found with id: " + line.bookingCostId()));
                access.verifyOrganization(cost.getTenantOrganization());
                if (cost.getPurchaseMethod() != PurchaseMethod.ON_ACCOUNT) {
                    throw new IllegalArgumentException("Alleen een inkooppost op rekening wordt gefactureerd");
                }
                match = previousMatches.get(cost.getBookingCostId()) == InvoiceLineMatch.NEW_COST
                        ? InvoiceLineMatch.NEW_COST : InvoiceLineMatch.SELECTED;
                if (match == InvoiceLineMatch.NEW_COST && !cost.isConfirmed()
                        && cost.getPurchasePrice().compareTo(line.amount()) != 0) {
                    requireNotNegative(line.amount());
                    cost = bookingCostRepository.save(cost.withPurchasePrice(line.amount()));
                }
            } else if (line.newCost() != null) {
                cost = createCost(invoice, line);
                match = InvoiceLineMatch.NEW_COST;
            }
            String description = line.description() == null || line.description().isBlank()
                    ? (cost != null ? cost.getDescription() : null) : line.description().strip();
            if (description == null) {
                throw new IllegalArgumentException("Een losse factuurregel heeft een omschrijving");
            }
            lineRepository.save(new PurchaseInvoiceLine(invoice, sequence++, cost, match, description, line.amount(),
                    line.isPartial()));
            if (cost != null) {
                linked.add(cost.getBookingCostId());
            }
        }
        return linked;
    }

    /** Een nieuwe inkooppost vanuit een factuurregel (§6.6): leverancier van de factuur, prijs = het regelbedrag. */
    private BookingCost createCost(PurchaseInvoice invoice, PurchaseInvoiceLineSaveDto line) {
        requireNotNegative(line.amount());
        InvoiceNewCostDto spec = line.newCost();
        String description = Stream.of(spec.description(), line.description())
                .filter(d -> d != null && !d.isBlank()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Een nieuwe inkooppost heeft een omschrijving"));
        CostCategory category = spec.category() != null ? spec.category()
                : spec.bookingId() == null ? CostCategory.ALGEMEEN : null;
        UUID costId = bookingCostService.create(new BookingCostCreateDto(spec.bookingId(), spec.bookingLineId(),
                spec.bookingActivityId(), invoice.getSupplier().getSupplierId(), null, description.strip(),
                PurchaseMethod.ON_ACCOUNT, category, line.amount(), null, null)).bookingCostId();
        BookingCost created = bookingCostRepository.findById(costId)
                .orElseThrow(() -> new EntityNotFoundException("Booking cost not found with id: " + costId));
        return bookingCostRepository.save(created.fromInvoice());
    }

    /** Inkoopposten die vanuit deze factuur gemaakt waren en nergens meer bij horen, verdwijnen weer. */
    private void removeOrphanedNewCosts(Map<UUID, InvoiceLineMatch> previousMatches, Set<UUID> kept) {
        previousMatches.forEach((costId, match) -> {
            if (match != InvoiceLineMatch.NEW_COST || kept.contains(costId)) {
                return;
            }
            bookingCostRepository.findById(costId).ifPresent(cost -> {
                if (!cost.isConfirmed() && !allocationRepository.existsForBookingCost(costId)
                        && !lineRepository.existsForBookingCost(costId)) {
                    bookingCostRepository.delete(cost);
                }
            });
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Controle en vrijgeven
    // ---------------------------------------------------------------------------------------------------------------

    private void verifyComplete(PurchaseInvoice invoice, List<PurchaseInvoiceLine> lines) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Vink minstens één inkooppost aan of voeg een regel toe");
        }
        if (lines.stream().anyMatch(l -> l.getBookingCost() == null)) {
            throw new IllegalArgumentException("Koppel elke regel aan een inkooppost, of maak er een nieuwe inkooppost van");
        }
        BigDecimal difference = invoice.getTotalAmount().subtract(sum(lines.stream().map(PurchaseInvoiceLine::getAmount)));
        if (difference.signum() != 0) {
            throw new IllegalArgumentException("Verschil € " + difference.toPlainString() + ": ontbreekt er een regel?");
        }
        for (InvoiceCostCheckDto check : checks(invoice, lines)) {
            if (check.finalInvoice() && check.invoicedBefore().add(check.invoicedNow()).signum() < 0) {
                throw new IllegalArgumentException("Er wordt meer gecrediteerd dan er gefactureerd is voor "
                        + check.description());
            }
        }
    }

    /** De controle per gekoppelde inkooppost (§6.5): de grens geldt per post, niet per factuur. */
    private List<InvoiceCostCheckDto> checks(PurchaseInvoice invoice, List<PurchaseInvoiceLine> lines) {
        Map<UUID, List<PurchaseInvoiceLine>> byCost = lines.stream()
                .filter(l -> l.getBookingCost() != null)
                .collect(Collectors.groupingBy(l -> l.getBookingCost().getBookingCostId(), LinkedHashMap::new,
                        Collectors.toList()));
        if (byCost.isEmpty()) {
            return List.of();
        }
        Map<UUID, BigDecimal> approvedBefore = lineRepository
                .findOtherLinesForCosts(byCost.keySet(), invoice.getPurchaseInvoiceId()).stream()
                .filter(l -> l.getPurchaseInvoice().getStatus() == PurchaseInvoiceStatus.APPROVED)
                .collect(Collectors.groupingBy(l -> l.getBookingCost().getBookingCostId(),
                        Collectors.reducing(BigDecimal.ZERO, PurchaseInvoiceLine::getAmount, BigDecimal::add)));

        List<InvoiceCostCheckDto> checks = new ArrayList<>();
        byCost.forEach((costId, costLines) -> {
            BookingCost cost = costLines.get(0).getBookingCost();
            BigDecimal before = approvedBefore.getOrDefault(costId, BigDecimal.ZERO);
            BigDecimal now = sum(costLines.stream().map(PurchaseInvoiceLine::getAmount));
            boolean finalInvoice = costLines.stream().anyMatch(l -> !l.isPartial());
            boolean fromThisInvoice = costLines.stream().anyMatch(l -> l.getMatchedBy() == InvoiceLineMatch.NEW_COST);
            BigDecimal agreed = cost.getPurchasePrice();
            BigDecimal difference = finalInvoice && invoice.getStatus() != PurchaseInvoiceStatus.APPROVED
                    ? before.add(now).subtract(agreed) : BigDecimal.ZERO;
            boolean above = finalInvoice && !fromThisInvoice && invoice.getStatus() != PurchaseInvoiceStatus.APPROVED
                    && !InvoiceTolerance.within(agreed, before.add(now));
            checks.add(new InvoiceCostCheckDto(costId,
                    cost.getBooking() == null ? null : cost.getBooking().getBookingId(),
                    cost.getBooking() == null ? null : cost.getBooking().getBookingNumber(),
                    cost.getDescription(), agreed, before, now, finalInvoice, difference,
                    InvoiceTolerance.limit(agreed), above, cost.isCreatedFromInvoice()));
        });
        return checks;
    }

    /** Een afwijking boven de tolerantie, of een regel zonder afspraak: bij meerdere goedkeurders een tweede persoon. */
    private static boolean needsReview(List<InvoiceCostCheckDto> checks) {
        return checks.stream().anyMatch(c -> c.aboveTolerance() || c.createdFromInvoice());
    }

    /**
     * Geeft per inkooppost de oudste open termijnen vrij tot het gefactureerde bedrag; bij de laatste factuur alles wat
     * nog open staat. Een termijn die op de factuur wachtte, krijgt zijn echte vervaldatum (§6.3).
     */
    private void release(BookingCost cost, boolean finalInvoice, BigDecimal invoicedNow, LocalDate invoiceDate,
                         LocalDateTime now, UUID accountId) {
        CostState state = ledger.load(cost);
        BigDecimal remaining = invoicedNow;
        for (InstallmentState s : state.installments()) {
            BookingCostInstallment installment = s.installment();
            if (installment.isCancelled() || s.payable().signum() == 0
                    || (installment.getReleasedAt() != null && !installment.isAwaitingInvoice())) {
                continue;
            }
            if (!finalInvoice) {
                if (installment.getKind() == InstallmentKind.CREDIT) {
                    continue;
                }
                if (remaining.signum() <= 0) {
                    break;
                }
                remaining = remaining.subtract(s.payable());
            }
            BookingCostInstallment changed = installment;
            if (changed.isAwaitingInvoice()) {
                int offset = changed.getInvoiceOffsetDays() == null ? 0 : changed.getInvoiceOffsetDays();
                changed = changed.withDueDate(invoiceDate.plusDays(offset));
            }
            if (changed.getReleasedAt() == null) {
                changed = changed.released(now, accountId);
            }
            installmentRepository.save(changed);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Open posten
    // ---------------------------------------------------------------------------------------------------------------

    private OpenCostDto openCost(BookingCost cost, BigDecimal already, BigDecimal toInvoice,
                                 Map<UUID, List<Traveler>> travelers, Map<UUID, List<BookingLine>> stays) {
        Booking booking = cost.getBooking();
        LocalDate from = null;
        LocalDate until = null;
        if (cost.getBookingLine() != null) {
            from = cost.getBookingLine().getFromDate();
            until = cost.getBookingLine().getUntilDate();
        } else if (cost.getBookingActivity() != null) {
            from = cost.getBookingActivity().getActivityDate();
            until = from;
        } else if (booking != null) {
            List<BookingLine> lines = stays.getOrDefault(booking.getBookingId(), List.of());
            from = lines.stream().map(BookingLine::getFromDate).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
            until = lines.stream().map(BookingLine::getUntilDate).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(from);
        }
        List<String> names = new ArrayList<>();
        int travelerCount = 0;
        if (booking != null) {
            if (booking.getBooker() != null) {
                names.add(fullName(booking.getBooker().getFirstname(), booking.getBooker().getPrefix(),
                        booking.getBooker().getLastname()));
            }
            List<Traveler> bookingTravelers = travelers.getOrDefault(booking.getBookingId(), List.of());
            travelerCount = bookingTravelers.size();
            bookingTravelers.stream()
                    .map(t -> fullName(t.getFirstname(), t.getPrefix(), t.getLastname()))
                    .filter(n -> !names.contains(n))
                    .forEach(names::add);
        }
        return new OpenCostDto(cost.getBookingCostId(), booking == null ? null : booking.getBookingId(),
                booking == null ? null : booking.getBookingNumber(), from, until, names, travelerCount,
                cost.getDescription(), cost.getSupplierReference(), cost.getSupplier().getSupplierId(),
                cost.getSupplier().getName(), cost.getPurchasePrice(), already, toInvoice, cost.isConfirmed());
    }

    private static OpenCostMatcher.Candidate candidate(BookingCost cost, OpenCostDto dto) {
        List<String> words = new ArrayList<>();
        words.add(cost.getDescription());
        if (cost.getBookingLine() != null && cost.getBookingLine().getAccommodation() != null) {
            words.add(cost.getBookingLine().getAccommodation().getName());
        }
        if (cost.getBookingActivity() != null && cost.getBookingActivity().getActivity() != null) {
            words.add(cost.getBookingActivity().getActivity().getName());
        }
        return new OpenCostMatcher.Candidate(dto.names(), dto.fromDate(), dto.untilDate(),
                List.of(dto.agreedPrice(), dto.toInvoice()), words,
                java.util.Arrays.asList(dto.bookingNumber(), dto.supplierReference()));
    }

    /** Overlapt met de periode; een post zonder datum (algemene kosten) staat er altijd in. */
    private static boolean inPeriod(OpenCostDto dto, LocalDate from, LocalDate until) {
        if (dto.fromDate() == null) {
            return true;
        }
        LocalDate end = dto.untilDate() != null ? dto.untilDate() : dto.fromDate();
        return (from == null || !end.isBefore(from)) && (until == null || !dto.fromDate().isAfter(until));
    }

    private static String fullName(String firstname, String prefix, String lastname) {
        return Stream.of(firstname, prefix, lastname)
                .filter(p -> p != null && !p.isBlank())
                .map(String::strip)
                .collect(Collectors.joining(" "));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hulp
    // ---------------------------------------------------------------------------------------------------------------

    private PurchaseInvoiceDto toDto(PurchaseInvoice invoice) {
        List<PurchaseInvoiceLine> lines = invoice.getPurchaseInvoiceId() == null ? List.of()
                : lineRepository.findByInvoiceId(invoice.getPurchaseInvoiceId());
        List<InvoiceCostCheckDto> checks = checks(invoice, lines);
        BigDecimal linesTotal = sum(lines.stream().map(PurchaseInvoiceLine::getAmount));
        BigDecimal difference = invoice.getTotalAmount().subtract(linesTotal);
        boolean secondPerson = invoice.getStatus() != PurchaseInvoiceStatus.APPROVED && needsReview(checks)
                && fourEyes.multipleApprovers(APPROVE_AUTHORITY);
        boolean canSubmit = invoice.getStatus() == PurchaseInvoiceStatus.RECEIVED && !lines.isEmpty()
                && lines.stream().allMatch(l -> l.getBookingCost() != null) && difference.signum() == 0;
        List<PurchaseInvoiceLineDto> lineDtos = lines.stream().map(l -> {
            BookingCost cost = l.getBookingCost();
            Booking booking = cost == null ? null : cost.getBooking();
            return new PurchaseInvoiceLineDto(l.getPurchaseInvoiceLineId(), l.getSequence(),
                    cost == null ? null : cost.getBookingCostId(), l.getMatchedBy(), l.getDescription(), l.getAmount(),
                    l.isPartial(), booking == null ? null : booking.getBookingId(),
                    booking == null ? null : booking.getBookingNumber(), cost == null ? null : cost.getDescription());
        }).toList();
        return new PurchaseInvoiceDto(invoice.getPurchaseInvoiceId(), invoice.getSupplier().getSupplierId(),
                invoice.getSupplier().getName(), invoice.getInvoiceNumber(), invoice.getInvoiceDate(),
                invoice.getDueDate(), invoice.getTotalAmount(), invoice.getStatus(), invoice.getFileName(), lineDtos,
                linesTotal, difference, checks, secondPerson, canSubmit, invoice.enteredBy(), invoice.getSubmittedAt(),
                invoice.getSubmittedBy(), invoice.getApprovedAt(), invoice.getApprovedBy(), invoice.getRejectionReason(),
                invoice.getCreatedAt(), invoice.getCreatedBy());
    }

    private Supplier ownSupplier(UUID supplierId) {
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new EntityNotFoundException("Supplier not found with id: " + supplierId));
        access.verifyOrganization(supplier.getTenantOrganization());
        return supplier;
    }

    private void verifyUniqueNumber(Supplier supplier, String number, UUID exceptId) {
        if (invoiceRepository.existsNumber(supplier.getTenantOrganization(), supplier.getSupplierId(), number, exceptId)) {
            throw new ConflictException("Factuur " + number + " van " + supplier.getName() + " is al ingevoerd");
        }
    }

    private PurchaseInvoice editableInvoice(UUID id) {
        PurchaseInvoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Purchase invoice not found with id: " + id));
        access.verifyOrganization(invoice.getTenantOrganization());
        return invoice;
    }

    private static void requireNotApproved(PurchaseInvoice invoice) {
        if (invoice.getStatus() == PurchaseInvoiceStatus.APPROVED) {
            throw new ConflictException("Een goedgekeurde factuur kan niet meer veranderen");
        }
    }

    private static void requireNotNegative(BigDecimal amount) {
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("Een nieuwe inkooppost kan niet negatief zijn; koppel een creditregel"
                    + " aan de bestaande inkooppost");
        }
    }

    private static BigDecimal sum(Stream<BigDecimal> amounts) {
        return amounts.reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
