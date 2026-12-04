package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.repository.BookingLineRepository;
import nl.puurkroatie.rds.purchase.dto.CoverageCheckDto;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.entity.BookingCostInstallment;
import nl.puurkroatie.rds.purchase.entity.BookingCostPriceChange;
import nl.puurkroatie.rds.purchase.entity.InstallmentKind;
import nl.puurkroatie.rds.purchase.repository.BookingCostInstallmentRepository;
import nl.puurkroatie.rds.purchase.repository.BookingCostPriceChangeRepository;
import nl.puurkroatie.rds.purchase.repository.BookingCostRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentRuleRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Wat met de termijnen van een inkooppost gebeurt bij bevestigen en bij een prijswijziging, en de dekking (§5.3, §10,
 * §12.4). Gedeeld door de inkoopposten en de inkoopfacturen.
 */
@Component
public class CostPlanner {

    private final BookingCostRepository bookingCostRepository;
    private final BookingCostInstallmentRepository installmentRepository;
    private final BookingCostPriceChangeRepository priceChangeRepository;
    private final SupplierPaymentRuleRepository ruleRepository;
    private final BookingLineRepository bookingLineRepository;
    private final PurchaseLedger ledger;
    private final BookerPayments bookerPayments;
    private final Clock clock;

    public CostPlanner(BookingCostRepository bookingCostRepository,
                       BookingCostInstallmentRepository installmentRepository,
                       BookingCostPriceChangeRepository priceChangeRepository,
                       SupplierPaymentRuleRepository ruleRepository,
                       BookingLineRepository bookingLineRepository,
                       PurchaseLedger ledger,
                       BookerPayments bookerPayments,
                       Clock clock) {
        this.bookingCostRepository = bookingCostRepository;
        this.installmentRepository = installmentRepository;
        this.priceChangeRepository = priceChangeRepository;
        this.ruleRepository = ruleRepository;
        this.bookingLineRepository = bookingLineRepository;
        this.ledger = ledger;
        this.bookerPayments = bookerPayments;
        this.clock = clock;
    }

    /**
     * Bevestigt de inkooppost en maakt de termijnen volgens het betaalschema van de leverancier, of de vaste regel als
     * die er geen heeft (§5.2).
     *
     * @param coverageAcknowledged of er een waarschuwing over de dekking was en de gebruiker toch doorging
     */
    public BookingCost confirm(BookingCost cost, boolean coverageAcknowledged) {
        List<InstallmentSchedule.Rule> rules = ruleRepository
                .findBySupplierSupplierIdOrderBySequence(cost.getSupplier().getSupplierId()).stream()
                .map(r -> new InstallmentSchedule.Rule(r.getPercentage(), r.getAnchor(), r.getOffsetDays()))
                .toList();
        LocalDateTime now = LocalDateTime.now(clock);
        BookingCost confirmed = bookingCostRepository.save(cost.confirmed(now, TenantContext.getAccountId(),
                rules.isEmpty(), coverageAcknowledged));

        List<InstallmentSchedule.Planned> planned = InstallmentSchedule.calculate(confirmed.getPurchasePrice(), rules,
                anchorDates(confirmed, now.toLocalDate()), now.toLocalDate());
        int sequence = 1;
        for (InstallmentSchedule.Planned p : planned) {
            installmentRepository.save(new BookingCostInstallment(confirmed, sequence++, p.kind(), p.amount(),
                    p.dueDate(), p.awaitingInvoice(), p.invoiceOffsetDays()));
        }
        return confirmed;
    }

    /**
     * Zet een nieuwe inkoopprijs, legt die vast in het logboek en past bij een bevestigde post de open termijnen aan.
     *
     * @param change de regel voor het logboek (oud en nieuw bedrag, reden)
     */
    public BookingCost changePrice(BookingCost cost, BookingCostPriceChange change) {
        CostState state = ledger.load(cost);
        BookingCost saved = bookingCostRepository.save(cost.withPurchasePrice(change.getNewPrice()));
        priceChangeRepository.save(change);
        if (saved.isConfirmed()) {
            rebalance(state, change.getNewPrice());
        }
        return saved;
    }

    /**
     * Na een prijswijziging van een bevestigde post: alleen open termijnen veranderen (§10). Een hogere prijs komt bij
     * het laatste open termijn; een lagere gaat eraf, van achter naar voren, tot wat al betaald of klaargezet is. Is er
     * niets open (meer), dan komt er een extra termijn (bijbetalen) of een tegoed (terugkrijgen).
     */
    public void rebalance(CostState state, BigDecimal newPrice) {
        List<InstallmentState> active = state.installments().stream()
                .filter(i -> !i.installment().isCancelled())
                .toList();
        BigDecimal current = active.stream()
                .map(i -> i.installment().getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal delta = newPrice.subtract(current);
        List<InstallmentState> open = active.stream()
                .filter(i -> i.installment().getKind() != InstallmentKind.CREDIT && i.payable().signum() > 0)
                .toList();

        if (delta.signum() > 0 && !open.isEmpty()) {
            BookingCostInstallment last = open.get(open.size() - 1).installment();
            installmentRepository.save(last.withAmount(last.getAmount().add(delta)));
            return;
        }
        for (int i = open.size() - 1; i >= 0 && delta.signum() < 0; i--) {
            InstallmentState s = open.get(i);
            BigDecimal reducible = s.payable().min(delta.negate());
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
    public CoverageCheckDto coverage(BookingCost cost) {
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
}
