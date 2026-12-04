package nl.puurkroatie.rds.purchase.service.impl;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.common.ConflictException;
import nl.puurkroatie.rds.purchase.dto.BookingCostDto;
import nl.puurkroatie.rds.purchase.dto.InstallmentUpdateDto;
import nl.puurkroatie.rds.purchase.dto.PaymentRegistrationDto;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.entity.BookingCostInstallment;
import nl.puurkroatie.rds.purchase.entity.SupplierPayment;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentAllocation;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentMethod;
import nl.puurkroatie.rds.purchase.repository.BookingCostInstallmentRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentAllocationRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentRepository;
import nl.puurkroatie.rds.purchase.service.CostState;
import nl.puurkroatie.rds.purchase.service.InstallmentService;
import nl.puurkroatie.rds.purchase.service.InstallmentState;
import nl.puurkroatie.rds.purchase.service.PurchaseAccess;
import nl.puurkroatie.rds.purchase.service.PurchaseLedger;
import nl.puurkroatie.rds.purchase.service.PurchaseLock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class InstallmentServiceImpl implements InstallmentService {

    private final BookingCostInstallmentRepository installmentRepository;
    private final SupplierPaymentRepository supplierPaymentRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;
    private final PurchaseLedger ledger;
    private final PurchaseAccess access;
    private final PurchaseLock lock;
    private final Clock clock;

    public InstallmentServiceImpl(BookingCostInstallmentRepository installmentRepository,
                                  SupplierPaymentRepository supplierPaymentRepository,
                                  SupplierPaymentAllocationRepository allocationRepository,
                                  PurchaseLedger ledger,
                                  PurchaseAccess access,
                                  PurchaseLock lock,
                                  Clock clock) {
        this.installmentRepository = installmentRepository;
        this.supplierPaymentRepository = supplierPaymentRepository;
        this.allocationRepository = allocationRepository;
        this.ledger = ledger;
        this.access = access;
        this.lock = lock;
        this.clock = clock;
    }

    @Override
    public BookingCostDto update(UUID installmentId, InstallmentUpdateDto dto) {
        BookingCostInstallment installment = editableInstallment(installmentId);
        CostState state = ledger.load(installment.getBookingCost());
        InstallmentState target = stateOf(state, installmentId);
        requireOpen(target);

        BigDecimal delta = dto.amount().subtract(installment.getAmount());
        if (delta.signum() != 0) {
            List<InstallmentState> active = state.installments().stream()
                    .filter(i -> !i.installment().isCancelled())
                    .toList();
            InstallmentState last = active.get(active.size() - 1);
            if (last.installment().getBookingCostInstallmentId().equals(installmentId)) {
                throw new IllegalArgumentException("Het laatste termijn is altijd de rest; pas een eerder termijn aan");
            }
            if (dto.amount().compareTo(target.paid().add(target.pending())) < 0 || dto.amount().signum() < 0) {
                throw new IllegalArgumentException("Het bedrag kan niet lager zijn dan wat al betaald of klaargezet is");
            }
            BigDecimal lastAmount = last.installment().getAmount().subtract(delta);
            if (lastAmount.compareTo(last.paid().add(last.pending())) < 0 || lastAmount.signum() < 0) {
                throw new IllegalArgumentException("Het laatste termijn kan niet lager worden dan wat er al op betaald is");
            }
            installmentRepository.save(last.installment().withAmount(lastAmount));
        }
        BookingCostInstallment changed = installment.withAmount(dto.amount());
        if (!dto.dueDate().equals(installment.getDueDate())) {
            changed = changed.withDueDate(dto.dueDate());
        }
        installmentRepository.save(changed);
        return ledger.toDto(ledger.load(installment.getBookingCost()));
    }

    @Override
    public BookingCostDto release(UUID installmentId) {
        BookingCostInstallment installment = editableInstallment(installmentId);
        InstallmentState target = stateOf(ledger.load(installment.getBookingCost()), installmentId);
        requireOpen(target);
        if (installment.getReleasedAt() == null) {
            installmentRepository.save(installment.released(LocalDateTime.now(clock), TenantContext.getAccountId()));
        }
        return ledger.toDto(ledger.load(installment.getBookingCost()));
    }

    @Override
    public BookingCostDto registerPayment(UUID installmentId, PaymentRegistrationDto dto) {
        BookingCostInstallment installment = editableInstallment(installmentId);
        lock.lock(installment.getTenantOrganization());
        InstallmentState target = stateOf(ledger.load(installment.getBookingCost()), installmentId);
        requireOpen(target);
        BigDecimal open = target.payable();
        if (open.signum() == 0) {
            throw new ConflictException("Dit termijn zit al in een betaalrun; zet de overboeking daar op betaald");
        }
        if (dto.amount().signum() == 0 || dto.amount().signum() != open.signum()
                || dto.amount().abs().compareTo(open.abs()) > 0) {
            throw new IllegalArgumentException("Het bedrag ligt tussen € 0 en wat nog open staat (" + open + ")");
        }
        BookingCost cost = installment.getBookingCost();
        SupplierPaymentMethod method = dto.paymentMethod() != null ? dto.paymentMethod() : SupplierPaymentMethod.TRANSFER;
        SupplierPayment payment = supplierPaymentRepository.save(SupplierPayment.paid(cost.getSupplier(), method,
                dto.amount(), dto.paymentDate(), blankToNull(dto.note())));
        allocationRepository.save(new SupplierPaymentAllocation(payment, installment, dto.amount()));
        return ledger.toDto(ledger.load(cost));
    }

    private BookingCostInstallment editableInstallment(UUID installmentId) {
        BookingCostInstallment installment = installmentRepository.findById(installmentId)
                .orElseThrow(() -> new EntityNotFoundException("Installment not found with id: " + installmentId));
        access.verifyOrganization(installment.getTenantOrganization());
        return installment;
    }

    private static InstallmentState stateOf(CostState state, UUID installmentId) {
        return state.installments().stream()
                .filter(i -> i.installment().getBookingCostInstallmentId().equals(installmentId))
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Installment not found with id: " + installmentId));
    }

    private static void requireOpen(InstallmentState state) {
        if (state.isSettled()) {
            throw new ConflictException("Dit termijn is al betaald of vervallen");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
