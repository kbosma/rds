package nl.puurkroatie.rds.purchase.mapper;

import nl.puurkroatie.rds.purchase.dto.BookingCostDto;
import nl.puurkroatie.rds.purchase.dto.InstallmentDto;
import nl.puurkroatie.rds.purchase.dto.PaymentAllocationDto;
import nl.puurkroatie.rds.purchase.dto.PriceChangeDto;
import nl.puurkroatie.rds.purchase.dto.SupplierPaymentRuleDto;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.entity.BookingCostInstallment;
import nl.puurkroatie.rds.purchase.entity.BookingCostPriceChange;
import nl.puurkroatie.rds.purchase.entity.InstallmentStatus;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentAllocation;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentRule;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.math.BigDecimal;
import java.util.List;

/** Van inkoop-entities naar DTO's. Afgeleide waarden (betaald, status) rekent de service uit en geeft ze mee. */
@Mapper(componentModel = "spring")
public interface PurchaseMapper {

    @Mapping(target = "bookingCostId", source = "cost.bookingCostId")
    @Mapping(target = "bookingId", source = "cost.booking.bookingId")
    @Mapping(target = "bookingLineId", source = "cost.bookingLine.bookingLineId")
    @Mapping(target = "bookingActivityId", source = "cost.bookingActivity.bookingActivityId")
    @Mapping(target = "supplierId", source = "cost.supplier.supplierId")
    @Mapping(target = "supplierName", source = "cost.supplier.name")
    @Mapping(target = "supplierListed", source = "cost.supplier.listed")
    @Mapping(target = "createdAt", source = "cost.createdAt")
    @Mapping(target = "createdBy", source = "cost.createdBy")
    @Mapping(target = "modifiedAt", source = "cost.modifiedAt")
    @Mapping(target = "modifiedBy", source = "cost.modifiedBy")
    @Mapping(target = "tenantOrganization", source = "cost.tenantOrganization")
    BookingCostDto toDto(BookingCost cost, BigDecimal paidAmount, BigDecimal openAmount,
                         List<InstallmentDto> installments, List<PriceChangeDto> priceChanges);

    @Mapping(target = "bookingCostInstallmentId", source = "installment.bookingCostInstallmentId")
    @Mapping(target = "sequence", source = "installment.sequence")
    @Mapping(target = "kind", source = "installment.kind")
    @Mapping(target = "amount", source = "installment.amount")
    @Mapping(target = "dueDate", source = "installment.dueDate")
    @Mapping(target = "awaitingInvoice", source = "installment.awaitingInvoice")
    @Mapping(target = "invoiceOffsetDays", source = "installment.invoiceOffsetDays")
    @Mapping(target = "releasedAt", source = "installment.releasedAt")
    @Mapping(target = "releasedBy", source = "installment.releasedBy")
    @Mapping(target = "cancelled", source = "installment.cancelled")
    InstallmentDto toDto(BookingCostInstallment installment, BigDecimal paidAmount, InstallmentStatus status,
                         boolean overdue, List<PaymentAllocationDto> payments);

    @Mapping(target = "supplierPaymentId", source = "supplierPayment.supplierPaymentId")
    @Mapping(target = "paymentAmount", source = "supplierPayment.amount")
    @Mapping(target = "paymentDate", source = "supplierPayment.paymentDate")
    @Mapping(target = "paymentMethod", source = "supplierPayment.paymentMethod")
    @Mapping(target = "status", source = "supplierPayment.status")
    @Mapping(target = "note", source = "supplierPayment.note")
    @Mapping(target = "receiptFileName", source = "supplierPayment.receiptFileName")
    @Mapping(target = "paymentBatchId", source = "supplierPayment.paymentBatch.paymentBatchId")
    @Mapping(target = "createdAt", source = "supplierPayment.createdAt")
    @Mapping(target = "createdBy", source = "supplierPayment.createdBy")
    PaymentAllocationDto toDto(SupplierPaymentAllocation allocation);

    @Mapping(target = "purchaseInvoiceId", source = "purchaseInvoice.purchaseInvoiceId")
    PriceChangeDto toDto(BookingCostPriceChange priceChange);

    SupplierPaymentRuleDto toDto(SupplierPaymentRule rule);
}
