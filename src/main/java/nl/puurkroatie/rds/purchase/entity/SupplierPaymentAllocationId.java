package nl.puurkroatie.rds.purchase.entity;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Samengestelde sleutel van {@link SupplierPaymentAllocation}. */
public class SupplierPaymentAllocationId implements Serializable {

    private UUID supplierPayment;
    private UUID installment;

    protected SupplierPaymentAllocationId() {
    }

    public SupplierPaymentAllocationId(UUID supplierPayment, UUID installment) {
        this.supplierPayment = supplierPayment;
        this.installment = installment;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SupplierPaymentAllocationId other)) {
            return false;
        }
        return Objects.equals(supplierPayment, other.supplierPayment) && Objects.equals(installment, other.installment);
    }

    @Override
    public int hashCode() {
        return Objects.hash(supplierPayment, installment);
    }
}
