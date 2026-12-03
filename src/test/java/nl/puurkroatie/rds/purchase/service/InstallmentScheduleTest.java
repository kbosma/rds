package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.entity.InstallmentKind;
import nl.puurkroatie.rds.purchase.entity.PaymentAnchor;
import nl.puurkroatie.rds.purchase.service.InstallmentSchedule.AnchorDates;
import nl.puurkroatie.rds.purchase.service.InstallmentSchedule.Planned;
import nl.puurkroatie.rds.purchase.service.InstallmentSchedule.Rule;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InstallmentScheduleTest {

    private static final LocalDate CONFIRMED = LocalDate.of(2027, 3, 1);
    private static final AnchorDates VILLA = new AnchorDates(CONFIRMED, LocalDate.of(2027, 6, 15), LocalDate.of(2027, 6, 22));

    // Het voorbeeld uit §5.3: villa € 1.000, 30% 14 dagen na bevestiging, rest 30 dagen vóór aankomst.
    @Test
    void villaExample_depositAndBalance() {
        List<Planned> plan = InstallmentSchedule.calculate(new BigDecimal("1000.00"),
                List.of(new Rule(new BigDecimal("30"), PaymentAnchor.CONFIRMATION, 14),
                        new Rule(null, PaymentAnchor.ARRIVAL, -30)),
                VILLA, CONFIRMED);

        assertThat(plan).containsExactly(
                new Planned(InstallmentKind.DEPOSIT, new BigDecimal("300.00"), LocalDate.of(2027, 3, 15), false, null),
                new Planned(InstallmentKind.BALANCE, new BigDecimal("700.00"), LocalDate.of(2027, 5, 16), false, null));
    }

    // §5.2: zonder eigen schema 100%, 30 dagen na factuurdatum; verwacht op de vertrekdatum, wacht op factuur.
    @Test
    void noRules_defaultRuleAwaitsInvoice() {
        List<Planned> plan = InstallmentSchedule.calculate(new BigDecimal("450.00"), List.of(), VILLA, CONFIRMED);

        assertThat(plan).containsExactly(
                new Planned(InstallmentKind.FULL, new BigDecimal("450.00"), LocalDate.of(2027, 6, 22), true, 30));
    }

    // Laatste termijn is de rest: geen afrondingsverschil.
    @Test
    void lastInstallmentIsTheRest_noRoundingDifference() {
        List<Planned> plan = InstallmentSchedule.calculate(new BigDecimal("100.00"),
                List.of(new Rule(new BigDecimal("33.33"), PaymentAnchor.CONFIRMATION, 0),
                        new Rule(new BigDecimal("33.33"), PaymentAnchor.CONFIRMATION, 10),
                        new Rule(null, PaymentAnchor.ARRIVAL, 0)),
                VILLA, CONFIRMED);

        assertThat(plan).extracting(Planned::amount).containsExactly(
                new BigDecimal("33.33"), new BigDecimal("33.33"), new BigDecimal("33.34"));
    }

    // Late boeking: vervaldatums in het verleden worden vandaag en vallen samen tot één termijn van 100%.
    @Test
    void lateBooking_pastDatesBecomeTodayAndMerge() {
        LocalDate today = LocalDate.of(2027, 6, 1);
        List<Planned> plan = InstallmentSchedule.calculate(new BigDecimal("1000.00"),
                List.of(new Rule(new BigDecimal("30"), PaymentAnchor.CONFIRMATION, 14),
                        new Rule(null, PaymentAnchor.ARRIVAL, -30)),
                new AnchorDates(today, LocalDate.of(2027, 6, 15), LocalDate.of(2027, 6, 22)), today);

        assertThat(plan).containsExactly(
                new Planned(InstallmentKind.FULL, new BigDecimal("1000.00"), today, false, null));
    }

    // Late boeking: het restant vervalt al vandaag, dan vervalt het voorschot niet pas over 14 dagen.
    @Test
    void lateBooking_depositNeverAfterBalance() {
        LocalDate today = LocalDate.of(2027, 6, 10);
        List<Planned> plan = InstallmentSchedule.calculate(new BigDecimal("1000.00"),
                List.of(new Rule(new BigDecimal("30"), PaymentAnchor.CONFIRMATION, 14),
                        new Rule(null, PaymentAnchor.ARRIVAL, -30)),
                new AnchorDates(today, LocalDate.of(2027, 6, 15), LocalDate.of(2027, 6, 22)), today);

        assertThat(plan).containsExactly(
                new Planned(InstallmentKind.FULL, new BigDecimal("1000.00"), today, false, null));
    }

    @Test
    void endOfMonth_usesLastDayOfArrivalMonth() {
        List<Planned> plan = InstallmentSchedule.calculate(new BigDecimal("240.00"),
                List.of(new Rule(new BigDecimal("100"), PaymentAnchor.END_OF_MONTH, 0)), VILLA, CONFIRMED);

        assertThat(plan).extracting(Planned::dueDate).containsExactly(LocalDate.of(2027, 6, 30));
    }

    @Test
    void missingArrival_fallsBackToConfirmation() {
        List<Planned> plan = InstallmentSchedule.calculate(new BigDecimal("50.00"),
                List.of(new Rule(null, PaymentAnchor.ARRIVAL, 7)), new AnchorDates(CONFIRMED, null, null), CONFIRMED);

        assertThat(plan).extracting(Planned::dueDate).containsExactly(CONFIRMED.plusDays(7));
    }

    @Test
    void zeroPrice_noInstallments() {
        assertThat(InstallmentSchedule.calculate(BigDecimal.ZERO, List.of(), VILLA, CONFIRMED)).isEmpty();
    }

    @Test
    void validate_acceptsRestAndExactHundred() {
        InstallmentSchedule.validate(List.of(new Rule(new BigDecimal("30"), PaymentAnchor.CONFIRMATION, 14),
                new Rule(null, PaymentAnchor.ARRIVAL, -30)));
        InstallmentSchedule.validate(List.of(new Rule(new BigDecimal("50"), PaymentAnchor.CONFIRMATION, 0),
                new Rule(new BigDecimal("50"), PaymentAnchor.ARRIVAL, -60)));
        InstallmentSchedule.validate(List.of());
    }

    @Test
    void validate_rejectsRestNotLast() {
        assertThatThrownBy(() -> InstallmentSchedule.validate(List.of(new Rule(null, PaymentAnchor.CONFIRMATION, 0),
                new Rule(new BigDecimal("50"), PaymentAnchor.ARRIVAL, 0))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validate_rejectsNotAddingUp() {
        assertThatThrownBy(() -> InstallmentSchedule.validate(List.of(new Rule(new BigDecimal("30"), PaymentAnchor.CONFIRMATION, 0),
                new Rule(new BigDecimal("50"), PaymentAnchor.ARRIVAL, 0))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> InstallmentSchedule.validate(List.of(new Rule(new BigDecimal("100"), PaymentAnchor.CONFIRMATION, 0),
                new Rule(null, PaymentAnchor.ARRIVAL, 0))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
