package nl.puurkroatie.rds.purchase.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * Welk deel van een betaling bij welk termijn hoort (betaling N — M termijn, §14.1): één overboeking voor drie
 * boekingen, een termijn in twee keer betaald, of kaartjes in bulk verdeeld over meerdere boekingen.
 */
@Entity
@Table(name = "supplier_payment_allocation")
@IdClass(SupplierPaymentAllocationId.class)
public class SupplierPaymentAllocation {

    @Id
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_payment_id", nullable = false)
    private SupplierPayment supplierPayment;

    @Id
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_cost_installment_id", nullable = false)
    private BookingCostInstallment installment;

    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    protected SupplierPaymentAllocation() {
    }

    public SupplierPaymentAllocation(SupplierPayment supplierPayment, BookingCostInstallment installment, BigDecimal amount) {
        this.supplierPayment = supplierPayment;
        this.installment = installment;
        this.amount = amount;
    }

    public SupplierPayment getSupplierPayment() {
        return supplierPayment;
    }

    public BookingCostInstallment getInstallment() {
        return installment;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}
