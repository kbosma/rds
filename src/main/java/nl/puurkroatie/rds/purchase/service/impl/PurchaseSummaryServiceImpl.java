package nl.puurkroatie.rds.purchase.service.impl;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.BookingActivity;
import nl.puurkroatie.rds.booking.entity.BookingLine;
import nl.puurkroatie.rds.booking.repository.BookingActivityRepository;
import nl.puurkroatie.rds.booking.repository.BookingLineRepository;
import nl.puurkroatie.rds.booking.repository.BookingRepository;
import nl.puurkroatie.rds.purchase.dto.PurchaseSummaryCostDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseSummaryCostDto.CostCheck;
import nl.puurkroatie.rds.purchase.dto.PurchaseSummaryDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseSummaryPartDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseSummaryPartDto.PartType;
import nl.puurkroatie.rds.purchase.dto.TrafficLight;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.repository.BookingCostRepository;
import nl.puurkroatie.rds.purchase.service.BookerPayments;
import nl.puurkroatie.rds.purchase.service.CostState;
import nl.puurkroatie.rds.purchase.service.PurchaseAccess;
import nl.puurkroatie.rds.purchase.service.PurchaseLedger;
import nl.puurkroatie.rds.purchase.service.PurchaseSummaryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;

@Service
@Transactional(readOnly = true)
public class PurchaseSummaryServiceImpl implements PurchaseSummaryService {

    private final BookingRepository bookingRepository;
    private final BookingLineRepository bookingLineRepository;
    private final BookingActivityRepository bookingActivityRepository;
    private final BookingCostRepository bookingCostRepository;
    private final PurchaseLedger ledger;
    private final PurchaseAccess access;
    private final BookerPayments bookerPayments;
    private final Clock clock;

    public PurchaseSummaryServiceImpl(BookingRepository bookingRepository,
                                      BookingLineRepository bookingLineRepository,
                                      BookingActivityRepository bookingActivityRepository,
                                      BookingCostRepository bookingCostRepository,
                                      PurchaseLedger ledger,
                                      PurchaseAccess access,
                                      BookerPayments bookerPayments,
                                      Clock clock) {
        this.bookingRepository = bookingRepository;
        this.bookingLineRepository = bookingLineRepository;
        this.bookingActivityRepository = bookingActivityRepository;
        this.bookingCostRepository = bookingCostRepository;
        this.ledger = ledger;
        this.access = access;
        this.bookerPayments = bookerPayments;
        this.clock = clock;
    }

    @Override
    public PurchaseSummaryDto forBooking(UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new EntityNotFoundException("Booking not found with id: " + bookingId));
        access.verifyVisible(booking.getTenantOrganization(), "Booking", bookingId);
        LocalDate today = LocalDate.now(clock);
        List<CostState> states = ledger.load(bookingCostRepository.findByBookingId(bookingId));

        List<PurchaseSummaryPartDto> parts = new ArrayList<>();
        bookingLineRepository.findByBookingBookingId(bookingId).stream()
                .sorted(Comparator.comparing(BookingLine::getFromDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(line -> parts.add(part(PartType.LINE, line.getBookingLineId(), line.getAccommodation().getName(),
                        line.getFromDate(), line.getUntilDate(), line.getPrice(),
                        costsOf(states, c -> c.getBookingLine() != null
                                && c.getBookingLine().getBookingLineId().equals(line.getBookingLineId())), today)));
        bookingActivityRepository.findByBookingBookingId(bookingId).stream()
                .sorted(Comparator.comparing(BookingActivity::getActivityDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(activity -> parts.add(part(PartType.ACTIVITY, activity.getBookingActivityId(),
                        activity.getActivity().getName(), activity.getActivityDate(), activity.getActivityDate(),
                        activity.getTotalPrice(), costsOf(states, c -> c.getBookingActivity() != null
                                && c.getBookingActivity().getBookingActivityId().equals(activity.getBookingActivityId())),
                        today)));
        List<CostState> bookingWide = costsOf(states, c -> c.getBookingLine() == null && c.getBookingActivity() == null);
        if (!bookingWide.isEmpty()) {
            parts.add(part(PartType.BOOKING, bookingId, null, null, null, null, bookingWide, today));
        }

        BigDecimal sales = parts.stream().map(PurchaseSummaryPartDto::salesPrice).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal purchase = sum(states, s -> s.cost().getPurchasePrice());
        BigDecimal paid = sum(states, CostState::paid);
        BigDecimal open = sum(states, CostState::open);
        BigDecimal overdue = sum(states, s -> s.overdue(today));
        BigDecimal committed = open.max(BigDecimal.ZERO);
        BigDecimal received = bookerPayments.received(bookingId);
        BigDecimal margin = sales.subtract(purchase);
        BigDecimal marginPercentage = sales.signum() == 0 ? null
                : margin.multiply(BigDecimal.valueOf(100)).divide(sales, 1, RoundingMode.HALF_UP);

        TrafficLight bookerLight = sales.signum() > 0 && received.compareTo(sales) < 0 ? TrafficLight.ORANGE : TrafficLight.GREEN;
        TrafficLight suppliersLight = parts.stream().map(PurchaseSummaryPartDto::light)
                .reduce(null, TrafficLight::worst);
        TrafficLight coverageLight = paid.compareTo(received) > 0 ? TrafficLight.RED
                : committed.signum() > 0 && received.compareTo(paid.add(committed)) < 0 ? TrafficLight.ORANGE
                : TrafficLight.GREEN;

        return new PurchaseSummaryDto(bookingId, sales, purchase, paid, open, overdue, committed, received, margin,
                marginPercentage, bookerLight, suppliersLight, coverageLight, parts);
    }

    private PurchaseSummaryPartDto part(PartType type, UUID id, String label, LocalDate from, LocalDate until,
                                        BigDecimal sales, List<CostState> costs, LocalDate today) {
        List<PurchaseSummaryCostDto> rows = costs.stream().map(s -> costRow(s, today)).toList();
        BigDecimal purchase = sum(costs, s -> s.cost().getPurchasePrice());
        BigDecimal margin = sales == null ? null : sales.subtract(purchase);
        TrafficLight light = rows.stream().map(PurchaseSummaryCostDto::light).reduce(null, TrafficLight::worst);
        return new PurchaseSummaryPartDto(type, id, label, from, until, sales, purchase, sum(costs, CostState::paid),
                sum(costs, CostState::open), margin, light, rows);
    }

    /** Het stoplicht van één inkooppost, volgens de beslisboom in §12.1. */
    private PurchaseSummaryCostDto costRow(CostState state, LocalDate today) {
        BookingCost cost = state.cost();
        CostCheck check = switch (cost.getPurchaseMethod()) {
            case NONE -> CostCheck.NOTHING_TO_PAY;
            case DIRECT -> state.hasReceipt() || cost.getPurchasePrice().signum() == 0
                    ? CostCheck.RECEIPT_PRESENT : CostCheck.RECEIPT_MISSING;
            case ON_ACCOUNT -> !cost.isConfirmed() ? CostCheck.NOT_CONFIRMED
                    : state.allSettled() ? CostCheck.PAID
                    : state.anyOverdue(today) ? CostCheck.OVERDUE
                    : CostCheck.OPEN;
        };
        TrafficLight light = switch (check) {
            case NOTHING_TO_PAY, RECEIPT_PRESENT, PAID -> TrafficLight.GREEN;
            case RECEIPT_MISSING, NOT_CONFIRMED, OPEN -> TrafficLight.ORANGE;
            case OVERDUE -> TrafficLight.RED;
        };
        return new PurchaseSummaryCostDto(cost.getBookingCostId(), cost.getDescription(),
                cost.getSupplier() == null ? null : cost.getSupplier().getName(), cost.getPurchaseMethod(),
                cost.getCategory(), cost.getPurchasePrice(), cost.getPriceStatus(), state.paid(), state.open(),
                light, check);
    }

    private static List<CostState> costsOf(List<CostState> states, Predicate<BookingCost> belongs) {
        return states.stream().filter(s -> belongs.test(s.cost())).toList();
    }

    private static BigDecimal sum(List<CostState> states, java.util.function.Function<CostState, BigDecimal> value) {
        return states.stream().map(value).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
