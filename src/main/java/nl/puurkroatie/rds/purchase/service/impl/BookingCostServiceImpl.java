package nl.puurkroatie.rds.purchase.service.impl;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.BookingActivity;
import nl.puurkroatie.rds.booking.entity.BookingLine;
import nl.puurkroatie.rds.booking.entity.Supplier;
import nl.puurkroatie.rds.booking.repository.BookingActivityRepository;
import nl.puurkroatie.rds.booking.repository.BookingLineRepository;
import nl.puurkroatie.rds.booking.repository.BookingRepository;
import nl.puurkroatie.rds.booking.repository.SupplierRepository;
import nl.puurkroatie.rds.common.ConflictException;
import nl.puurkroatie.rds.common.DeletionBlockedException;
import nl.puurkroatie.rds.purchase.dto.BookingCostCreateDto;
import nl.puurkroatie.rds.purchase.dto.BookingCostDto;
import nl.puurkroatie.rds.purchase.dto.BookingCostUpdateDto;
import nl.puurkroatie.rds.purchase.dto.CoverageCheckDto;
import nl.puurkroatie.rds.purchase.dto.DirectPaymentDto;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.entity.BookingCostInstallment;
import nl.puurkroatie.rds.purchase.entity.BookingCostPriceChange;
import nl.puurkroatie.rds.purchase.entity.CostCategory;
import nl.puurkroatie.rds.purchase.entity.InstallmentKind;
import nl.puurkroatie.rds.purchase.entity.PriceChangeReason;
import nl.puurkroatie.rds.purchase.entity.PriceStatus;
import nl.puurkroatie.rds.purchase.entity.PurchaseMethod;
import nl.puurkroatie.rds.purchase.entity.SupplierPayment;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentAllocation;
import nl.puurkroatie.rds.purchase.repository.BookingCostInstallmentRepository;
import nl.puurkroatie.rds.purchase.repository.BookingCostPriceChangeRepository;
import nl.puurkroatie.rds.purchase.repository.BookingCostRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentAllocationRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentRuleRepository;
import nl.puurkroatie.rds.purchase.service.BookerPayments;
import nl.puurkroatie.rds.purchase.service.BookingCostService;
import nl.puurkroatie.rds.purchase.service.CostState;
import nl.puurkroatie.rds.purchase.service.CoverageWarningException;
import nl.puurkroatie.rds.purchase.service.InstallmentSchedule;
import nl.puurkroatie.rds.purchase.service.InstallmentState;
import nl.puurkroatie.rds.purchase.service.PurchaseAccess;
import nl.puurkroatie.rds.purchase.service.PurchaseLedger;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class BookingCostServiceImpl implements BookingCostService {

    private final BookingCostRepository bookingCostRepository;
    private final BookingCostInstallmentRepository installmentRepository;
    private final BookingCostPriceChangeRepository priceChangeRepository;
    private final SupplierPaymentRepository supplierPaymentRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;
    private final SupplierPaymentRuleRepository ruleRepository;
    private final BookingRepository bookingRepository;
    private final BookingLineRepository bookingLineRepository;
    private final BookingActivityRepository bookingActivityRepository;
    private final SupplierRepository supplierRepository;
    private final PurchaseLedger ledger;
    private final PurchaseAccess access;
    private final BookerPayments bookerPayments;
    private final Clock clock;

    public BookingCostServiceImpl(BookingCostRepository bookingCostRepository,
                                  BookingCostInstallmentRepository installmentRepository,
                                  BookingCostPriceChangeRepository priceChangeRepository,
                                  SupplierPaymentRepository supplierPaymentRepository,
                                  SupplierPaymentAllocationRepository allocationRepository,
                                  SupplierPaymentRuleRepository ruleRepository,
                                  BookingRepository bookingRepository,
                                  BookingLineRepository bookingLineRepository,
                                  BookingActivityRepository bookingActivityRepository,
                                  SupplierRepository supplierRepository,
                                  PurchaseLedger ledger,
                                  PurchaseAccess access,
                                  BookerPayments bookerPayments,
                                  Clock clock) {
        this.bookingCostRepository = bookingCostRepository;
        this.installmentRepository = installmentRepository;
        this.priceChangeRepository = priceChangeRepository;
        this.supplierPaymentRepository = supplierPaymentRepository;
        this.allocationRepository = allocationRepository;
        this.ruleRepository = ruleRepository;
        this.bookingRepository = bookingRepository;
        this.bookingLineRepository = bookingLineRepository;
        this.bookingActivityRepository = bookingActivityRepository;
        this.supplierRepository = supplierRepository;
        this.ledger = ledger;
        this.access = access;
        this.bookerPayments = bookerPayments;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingCostDto> findByBookingId(UUID bookingId) {
        Booking booking = visibleBooking(bookingId);
        return ledger.load(bookingCostRepository.findByBookingId(booking.getBookingId())).stream()
                .map(ledger::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BookingCostDto findById(UUID id) {
        BookingCost cost = bookingCostRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Booking cost not found with id: " + id));
        access.verifyVisible(cost.getTenantOrganization(), "Booking cost", id);
        return ledger.toDto(ledger.load(cost));
    }

    @Override
    public BookingCostDto create(BookingCostCreateDto dto) {
        Booking booking = dto.bookingId() == null ? null : bookingRepository.findById(dto.bookingId())
                .orElseThrow(() -> new EntityNotFoundException("Booking not found with id: " + dto.bookingId()));
        if (booking != null) {
            access.verifyOrganization(booking.getTenantOrganization());
        }
        BookingLine line = resolveLine(dto.bookingLineId(), booking);
        BookingActivity activity = resolveActivity(dto.bookingActivityId(), booking);
        if (line != null && activity != null) {
            throw new IllegalArgumentException("Een inkooppost hoort bij een boekingsregel óf een activiteit, niet bij allebei");
        }
        Supplier supplier = resolveSupplier(dto.supplierId(), dto.newSupplierName());
        verifyMethodRules(dto.purchaseMethod(), supplier, dto.purchasePrice(), dto.directPayment());

        CostCategory category = dto.category() != null ? dto.category() : deriveCategory(line, activity);
        BookingCost cost = new BookingCost(booking, line, activity, supplier, dto.description().strip(),
                dto.purchaseMethod(), category, dto.purchasePrice(), PriceStatus.ESTIMATED,
                blankToNull(dto.supplierReference()));
        if (dto.purchaseMethod() != PurchaseMethod.ON_ACCOUNT) {
            // Direct gekocht en geen inkoop zijn meteen afgesproken: er valt niets meer te bevestigen.
            cost = cost.confirmed(LocalDateTime.now(clock), TenantContext.getAccountId(), false, false);
        }
        BookingCost saved = bookingCostRepository.save(cost);

        if (dto.purchaseMethod() == PurchaseMethod.DIRECT && saved.getPurchasePrice().signum() > 0) {
            DirectPaymentDto payment = dto.directPayment();
            BookingCostInstallment installment = installmentRepository.save(new BookingCostInstallment(saved, 1,
                    InstallmentKind.FULL, saved.getPurchasePrice(), payment.paymentDate(), false, null));
            SupplierPayment paid = supplierPaymentRepository.save(SupplierPayment.paid(supplier,
                    payment.paymentMethod(), saved.getPurchasePrice(), payment.paymentDate(), blankToNull(payment.note())));
            allocationRepository.save(new SupplierPaymentAllocation(paid, installment, saved.getPurchasePrice()));
        }
        return ledger.toDto(ledger.load(saved));
    }

    @Override
    public BookingCostDto update(UUID id, BookingCostUpdateDto dto) {
        BookingCost existing = editableCost(id);
        Supplier supplier = resolveSupplier(dto.supplierId(), dto.newSupplierName());
        CostState state = ledger.load(existing);
        if (state.hasPayments() && !sameSupplier(existing.getSupplier(), supplier)) {
            throw new ConflictException("De leverancier kan niet meer veranderen: er is al iets aan hem betaald");
        }
        verifyMethodRules(existing.getPurchaseMethod(), supplier, dto.purchasePrice(), null);

        BigDecimal oldPrice = existing.getPurchasePrice();
        BookingCost saved = bookingCostRepository.save(existing.withDetails(supplier, dto.description().strip(),
                dto.category(), blankToNull(dto.supplierReference()), dto.purchasePrice()));
        if (oldPrice.compareTo(dto.purchasePrice()) != 0) {
            priceChangeRepository.save(new BookingCostPriceChange(saved, oldPrice, dto.purchasePrice(),
                    PriceChangeReason.MANUAL, false));
            if (saved.isConfirmed()) {
                rebalance(state, dto.purchasePrice());
            }
        }
        return ledger.toDto(ledger.load(saved));
    }

    @Override
    public void delete(UUID id) {
        BookingCost existing = editableCost(id);
        if (allocationRepository.existsForBookingCost(id)) {
            throw new DeletionBlockedException("This purchase item cannot be deleted: payments to the supplier have"
                    + " been recorded for it, which must be kept as history.");
        }
        bookingCostRepository.delete(existing);
    }

    @Override
    @Transactional(readOnly = true)
    public CoverageCheckDto coverageCheck(UUID id) {
        BookingCost cost = bookingCostRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Booking cost not found with id: " + id));
        access.verifyVisible(cost.getTenantOrganization(), "Booking cost", id);
        return coverage(cost);
    }

    @Override
    public BookingCostDto confirm(UUID id, boolean acknowledgeCoverage) {
        BookingCost existing = editableCost(id);
        if (existing.getPurchaseMethod() != PurchaseMethod.ON_ACCOUNT) {
            throw new IllegalArgumentException("Alleen een inkooppost op rekening wordt bevestigd");
        }
        if (existing.isConfirmed()) {
            throw new ConflictException("Deze inkooppost is al bevestigd");
        }
        CoverageCheckDto coverage = coverage(existing);
        if (coverage.warning() && !acknowledgeCoverage) {
            throw new CoverageWarningException("De boeker heeft nog niet genoeg betaald: ontvangen "
                    + coverage.receivedFromBooker() + ", aan leveranciers na deze bevestiging "
                    + coverage.paidToSuppliers().add(coverage.committedToSuppliers()).add(coverage.thisCost())
                    + ". Toch bevestigen?");
        }

        List<InstallmentSchedule.Rule> rules = ruleRepository
                .findBySupplierSupplierIdOrderBySequence(existing.getSupplier().getSupplierId()).stream()
                .map(r -> new InstallmentSchedule.Rule(r.getPercentage(), r.getAnchor(), r.getOffsetDays()))
                .toList();
        LocalDateTime now = LocalDateTime.now(clock);
        BookingCost confirmed = bookingCostRepository.save(existing.confirmed(now, TenantContext.getAccountId(),
                rules.isEmpty(), coverage.warning()));

        List<InstallmentSchedule.Planned> planned = InstallmentSchedule.calculate(confirmed.getPurchasePrice(), rules,
                anchorDates(confirmed, now.toLocalDate()), now.toLocalDate());
        int sequence = 1;
        for (InstallmentSchedule.Planned p : planned) {
            installmentRepository.save(new BookingCostInstallment(confirmed, sequence++, p.kind(), p.amount(),
                    p.dueDate(), p.awaitingInvoice(), p.invoiceOffsetDays()));
        }
        return ledger.toDto(ledger.load(confirmed));
    }

    /**
     * Na een prijswijziging van een bevestigde post: alleen open termijnen veranderen (§10). Een hogere prijs komt bij
     * het laatste open termijn; een lagere gaat eraf, van achter naar voren, tot wat al betaald is. Is er niets open
     * (meer), dan komt er een extra termijn (bijbetalen) of een tegoed (terugkrijgen).
     */
    private void rebalance(CostState state, BigDecimal newPrice) {
        List<InstallmentState> active = state.installments().stream()
                .filter(i -> !i.installment().isCancelled())
                .toList();
        BigDecimal current = active.stream()
                .map(i -> i.installment().getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal delta = newPrice.subtract(current);
        List<InstallmentState> open = active.stream()
                .filter(i -> i.installment().getKind() != InstallmentKind.CREDIT && i.open().signum() > 0)
                .toList();

        if (delta.signum() > 0 && !open.isEmpty()) {
            BookingCostInstallment last = open.get(open.size() - 1).installment();
            installmentRepository.save(last.withAmount(last.getAmount().add(delta)));
            return;
        }
        for (int i = open.size() - 1; i >= 0 && delta.signum() < 0; i--) {
            InstallmentState s = open.get(i);
            BigDecimal reducible = s.open().min(delta.negate());
            installmentRepository.save(s.installment().withAmount(s.installment().getAmount().subtract(reducible)));
            delta = delta.add(reducible);
        }
        if (delta.signum() != 0) {
            int nextSequence = state.installments().stream()
                    .mapToInt(i -> i.installment().getSequence()).max().orElse(0) + 1;
            installmentRepository.save(new BookingCostInstallment(state.cost(), nextSequence,
                    delta.signum() > 0 ? InstallmentKind.BALANCE : InstallmentKind.CREDIT, delta,
                    LocalDate.now(clock), false, null));
        }
    }

    /**
     * Ontvangen van de boeker tegenover betaald en bevestigd aan leveranciers, plus deze post (§12.4). Algemene kosten
     * (zonder boeking) hebben geen boeker en geven nooit een waarschuwing.
     */
    private CoverageCheckDto coverage(BookingCost cost) {
        BigDecimal thisCost = cost.isConfirmed() ? BigDecimal.ZERO : cost.getPurchasePrice();
        if (cost.getBooking() == null) {
            return new CoverageCheckDto(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, thisCost, false);
        }
        UUID bookingId = cost.getBooking().getBookingId();
        List<CostState> states = ledger.load(bookingCostRepository.findByBookingId(bookingId));
        BigDecimal paid = states.stream().map(CostState::paid).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal committed = states.stream().map(CostState::open).reduce(BigDecimal.ZERO, BigDecimal::add)
                .max(BigDecimal.ZERO);
        BigDecimal received = bookerPayments.received(bookingId);
        boolean warning = thisCost.signum() > 0 && received.compareTo(paid.add(committed).add(thisCost)) < 0;
        return new CoverageCheckDto(received, paid, committed, thisCost, warning);
    }

    /**
     * Ankerdatums (§5.1): bij een regel aankomst en vertrek van het verblijf, bij een activiteit twee keer de
     * activiteitsdatum, bij de hele boeking twee keer de eerste dag van de reis. Ontbreekt een datum, dan telt de
     * bevestigingsdatum.
     */
    private InstallmentSchedule.AnchorDates anchorDates(BookingCost cost, LocalDate confirmation) {
        if (cost.getBookingLine() != null) {
            return new InstallmentSchedule.AnchorDates(confirmation, cost.getBookingLine().getFromDate(),
                    cost.getBookingLine().getUntilDate());
        }
        if (cost.getBookingActivity() != null) {
            LocalDate date = cost.getBookingActivity().getActivityDate();
            return new InstallmentSchedule.AnchorDates(confirmation, date, date);
        }
        if (cost.getBooking() != null) {
            LocalDate first = bookingLineRepository.firstFromDateByBookingId(cost.getBooking().getBookingId());
            return new InstallmentSchedule.AnchorDates(confirmation, first, first);
        }
        return new InstallmentSchedule.AnchorDates(confirmation, null, null);
    }

    private void verifyMethodRules(PurchaseMethod method, Supplier supplier, BigDecimal price, DirectPaymentDto payment) {
        switch (method) {
            case ON_ACCOUNT -> {
                if (supplier == null) {
                    throw new IllegalArgumentException("Een inkooppost op rekening heeft een leverancier");
                }
            }
            case DIRECT -> {
                if (payment == null && price.signum() > 0) {
                    throw new IllegalArgumentException("Bij direct gekocht hoort hoe en wanneer er is betaald");
                }
            }
            case NONE -> {
                if (price.signum() != 0) {
                    throw new IllegalArgumentException("Bij geen inkoop is de inkoopprijs € 0");
                }
            }
        }
    }

    private BookingCost editableCost(UUID id) {
        BookingCost cost = bookingCostRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Booking cost not found with id: " + id));
        access.verifyOrganization(cost.getTenantOrganization());
        return cost;
    }

    private Booking visibleBooking(UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new EntityNotFoundException("Booking not found with id: " + bookingId));
        access.verifyVisible(booking.getTenantOrganization(), "Booking", bookingId);
        return booking;
    }

    private BookingLine resolveLine(UUID lineId, Booking booking) {
        if (lineId == null) {
            return null;
        }
        BookingLine line = bookingLineRepository.findById(lineId)
                .orElseThrow(() -> new EntityNotFoundException("Booking line not found with id: " + lineId));
        if (booking == null || !line.getBooking().getBookingId().equals(booking.getBookingId())) {
            throw new IllegalArgumentException("De boekingsregel hoort niet bij deze boeking");
        }
        return line;
    }

    private BookingActivity resolveActivity(UUID activityId, Booking booking) {
        if (activityId == null) {
            return null;
        }
        BookingActivity activity = bookingActivityRepository.findById(activityId)
                .orElseThrow(() -> new EntityNotFoundException("Booking activity not found with id: " + activityId));
        if (booking == null || !activity.getBooking().getBookingId().equals(booking.getBookingId())) {
            throw new IllegalArgumentException("De activiteit hoort niet bij deze boeking");
        }
        return activity;
    }

    /** Een bestaande leverancier van de eigen organisatie, of een nieuwe losse leverancier (§4.4). */
    private Supplier resolveSupplier(UUID supplierId, String newSupplierName) {
        String newName = blankToNull(newSupplierName);
        if (supplierId != null && newName != null) {
            throw new IllegalArgumentException("Kies een bestaande leverancier óf geef de naam van een nieuwe losse leverancier");
        }
        if (supplierId != null) {
            Supplier supplier = supplierRepository.findById(supplierId)
                    .orElseThrow(() -> new EntityNotFoundException("Supplier not found with id: " + supplierId));
            access.verifyOrganization(supplier.getTenantOrganization());
            return supplier;
        }
        return newName == null ? null : supplierRepository.save(Supplier.unlisted(newName));
    }

    /** De soort volgt uit het onderdeel: een regel is accommodatie, een activiteit krijgt de soort van haar type. */
    private static CostCategory deriveCategory(BookingLine line, BookingActivity activity) {
        if (line != null) {
            return CostCategory.ACCOMMODATIE;
        }
        if (activity != null && activity.getActivity().getActivityType() != null) {
            return CostCategory.valueOf(activity.getActivity().getActivityType().name());
        }
        return CostCategory.ALGEMEEN;
    }

    private static boolean sameSupplier(Supplier a, Supplier b) {
        UUID idA = a == null ? null : a.getSupplierId();
        UUID idB = b == null ? null : b.getSupplierId();
        return java.util.Objects.equals(idA, idB);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
