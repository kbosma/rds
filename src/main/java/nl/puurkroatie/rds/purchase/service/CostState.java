package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.entity.BookingCostPriceChange;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Een inkooppost met zijn termijnen (en wat erop betaald is) en zijn logboek van prijswijzigingen. */
public record CostState(BookingCost cost, List<InstallmentState> installments, List<BookingCostPriceChange> priceChanges) {

    public BigDecimal paid() {
        return installments.stream().map(InstallmentState::paid).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal open() {
        return installments.stream().map(InstallmentState::open).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Nog open en over de vervaldatum. */
    public BigDecimal overdue(LocalDate today) {
        return installments.stream()
                .filter(i -> i.isOverdue(today))
                .map(InstallmentState::open)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public boolean anyOverdue(LocalDate today) {
        return installments.stream().anyMatch(i -> i.isOverdue(today));
    }

    public boolean allSettled() {
        return installments.stream().allMatch(InstallmentState::isSettled);
    }

    /** Of er bij minstens één betaling een bewijs (bon, orderbevestiging) zit. */
    public boolean hasReceipt() {
        return installments.stream()
                .flatMap(i -> i.allocations().stream())
                .anyMatch(a -> a.getSupplierPayment().hasReceipt());
    }

    public boolean hasPayments() {
        return installments.stream().anyMatch(i -> !i.allocations().isEmpty());
    }
}
