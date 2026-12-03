package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.entity.BookingCostInstallment;
import nl.puurkroatie.rds.purchase.entity.InstallmentStatus;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentAllocation;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Een termijn met wat erop betaald is, en de daaruit afgeleide status (§5.4). Betaald wordt nooit opgeslagen: het volgt
 * uit de allocaties van betalingen met status {@code PAID}, zodat het niet uit de pas kan lopen.
 */
public record InstallmentState(BookingCostInstallment installment, List<SupplierPaymentAllocation> allocations) {

    public BigDecimal paid() {
        return allocations.stream()
                .filter(a -> a.getSupplierPayment().getStatus() == SupplierPaymentStatus.PAID)
                .map(SupplierPaymentAllocation::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Nog te betalen (negatief bij een tegoed dat nog terug moet komen); 0 bij een vervallen termijn. */
    public BigDecimal open() {
        return installment.isCancelled() ? BigDecimal.ZERO : installment.getAmount().subtract(paid());
    }

    public boolean isSettled() {
        return installment.isCancelled() || open().signum() == 0;
    }

    public InstallmentStatus status() {
        if (installment.isCancelled()) {
            return InstallmentStatus.CANCELLED;
        }
        if (open().signum() == 0) {
            return InstallmentStatus.PAID;
        }
        if (paid().signum() != 0) {
            return InstallmentStatus.PARTIALLY_PAID;
        }
        if (installment.getReleasedAt() != null) {
            return InstallmentStatus.RELEASED;
        }
        return installment.isAwaitingInvoice() ? InstallmentStatus.AWAITING_INVOICE : InstallmentStatus.OPEN;
    }

    /** Over de vervaldatum en nog open; nooit zolang het termijn op de factuur wacht. */
    public boolean isOverdue(LocalDate today) {
        return !isSettled() && !installment.isAwaitingInvoice() && installment.getDueDate().isBefore(today);
    }
}
