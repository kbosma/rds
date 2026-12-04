package nl.puurkroatie.rds.purchase.service.impl;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.common.ConflictException;
import nl.puurkroatie.rds.purchase.dto.BookingCostDto;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.entity.SupplierPayment;
import nl.puurkroatie.rds.purchase.entity.ExportItemType;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentAllocation;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentStatus;
import nl.puurkroatie.rds.purchase.repository.AccountingExportItemRepository;
import nl.puurkroatie.rds.purchase.repository.BankTransactionRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentAllocationRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentRepository;
import nl.puurkroatie.rds.purchase.service.PurchaseAccess;
import nl.puurkroatie.rds.purchase.service.PurchaseLedger;
import nl.puurkroatie.rds.purchase.service.PurchaseLock;
import nl.puurkroatie.rds.purchase.service.SupplierPaymentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class SupplierPaymentServiceImpl implements SupplierPaymentService {

    /** Bewijs is een pdf of een foto (bon). */
    private static final Set<String> RECEIPT_TYPES = Set.of("application/pdf", "image/jpeg", "image/png", "image/webp");

    private final SupplierPaymentRepository supplierPaymentRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;
    private final PurchaseLedger ledger;
    private final PurchaseAccess access;
    private final BankTransactionRepository bankTransactionRepository;
    private final AccountingExportItemRepository exportItemRepository;
    private final PurchaseLock lock;

    public SupplierPaymentServiceImpl(SupplierPaymentRepository supplierPaymentRepository,
                                      SupplierPaymentAllocationRepository allocationRepository,
                                      PurchaseLedger ledger,
                                      PurchaseAccess access,
                                      BankTransactionRepository bankTransactionRepository,
                                      AccountingExportItemRepository exportItemRepository,
                                      PurchaseLock lock) {
        this.supplierPaymentRepository = supplierPaymentRepository;
        this.allocationRepository = allocationRepository;
        this.ledger = ledger;
        this.access = access;
        this.bankTransactionRepository = bankTransactionRepository;
        this.exportItemRepository = exportItemRepository;
        this.lock = lock;
    }

    @Override
    public BookingCostDto attachReceipt(UUID supplierPaymentId, Receipt receipt) {
        SupplierPayment payment = editablePayment(supplierPaymentId);
        if (receipt.content() == null || receipt.content().length == 0) {
            throw new IllegalArgumentException("Het bestand is leeg");
        }
        if (receipt.contentType() == null || !RECEIPT_TYPES.contains(receipt.contentType())) {
            throw new IllegalArgumentException("Een bewijs is een pdf of een afbeelding (jpg, png, webp)");
        }
        String fileName = receipt.fileName() == null || receipt.fileName().isBlank() ? "bewijs" : receipt.fileName().strip();
        supplierPaymentRepository.save(payment.withReceipt(receipt.content(), fileName, receipt.contentType()));
        return costOf(supplierPaymentId);
    }

    @Override
    @Transactional(readOnly = true)
    public Receipt receipt(UUID supplierPaymentId) {
        SupplierPayment payment = supplierPaymentRepository.findById(supplierPaymentId)
                .orElseThrow(() -> new EntityNotFoundException("Supplier payment not found with id: " + supplierPaymentId));
        access.verifyVisible(payment.getTenantOrganization(), "Supplier payment", supplierPaymentId);
        if (!payment.hasReceipt()) {
            throw new EntityNotFoundException("No receipt for supplier payment " + supplierPaymentId);
        }
        return new Receipt(payment.getReceiptFile(), payment.getReceiptFileName(), payment.getReceiptContentType());
    }

    @Override
    public BookingCostDto delete(UUID supplierPaymentId) {
        SupplierPayment payment = editablePayment(supplierPaymentId);
        if (payment.getPaymentBatch() != null) {
            throw new ConflictException("Deze overboeking hoort bij een betaalrun; wijzig haar in de betaalrun");
        }
        lock.lock(payment.getTenantOrganization());
        if (!bankTransactionRepository.findBySupplierPaymentIds(List.of(supplierPaymentId)).isEmpty()) {
            throw new ConflictException("Deze betaling is gekoppeld aan het bankafschrift; maak die koppeling ongedaan");
        }
        BookingCost cost = singleCost(supplierPaymentId);
        if (exportItemRepository.isExported(ExportItemType.SUPPLIER_PAYMENT, supplierPaymentId)) {
            // Al naar de boekhouding: bewaren als vervallen, zodat de volgende export het terugdraait.
            supplierPaymentRepository.save(payment.withStatus(SupplierPaymentStatus.FAILED, null,
                    "Verwijderd na export naar de boekhouding"));
        } else {
            allocationRepository.deleteAll(allocationRepository.findBySupplierPaymentId(supplierPaymentId));
            supplierPaymentRepository.delete(payment);
        }
        supplierPaymentRepository.flush();
        return ledger.toDto(ledger.load(cost));
    }

    private BookingCostDto costOf(UUID supplierPaymentId) {
        return ledger.toDto(ledger.load(singleCost(supplierPaymentId)));
    }

    /** In fase 1 hoort elke betaling bij precies één inkooppost (handmatig vastgelegd per termijn). */
    private BookingCost singleCost(UUID supplierPaymentId) {
        List<SupplierPaymentAllocation> allocations = allocationRepository.findBySupplierPaymentId(supplierPaymentId);
        return allocations.stream()
                .map(a -> a.getInstallment().getBookingCost())
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Supplier payment " + supplierPaymentId
                        + " is not linked to a purchase item"));
    }

    private SupplierPayment editablePayment(UUID supplierPaymentId) {
        SupplierPayment payment = supplierPaymentRepository.findById(supplierPaymentId)
                .orElseThrow(() -> new EntityNotFoundException("Supplier payment not found with id: " + supplierPaymentId));
        access.verifyOrganization(payment.getTenantOrganization());
        return payment;
    }
}
