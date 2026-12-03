package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.BookingCostDto;
import nl.puurkroatie.rds.purchase.dto.InstallmentDto;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.entity.BookingCostInstallment;
import nl.puurkroatie.rds.purchase.entity.BookingCostPriceChange;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentAllocation;
import nl.puurkroatie.rds.purchase.mapper.PurchaseMapper;
import nl.puurkroatie.rds.purchase.repository.BookingCostInstallmentRepository;
import nl.puurkroatie.rds.purchase.repository.BookingCostPriceChangeRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentAllocationRepository;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Laadt inkoopposten met hun termijnen, betalingen en prijswijzigingen in een paar queries, en zet ze om naar DTO's.
 * Gedeeld door de inkoopservices en het controle-overzicht.
 */
@Component
public class PurchaseLedger {

    private final BookingCostInstallmentRepository installmentRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;
    private final BookingCostPriceChangeRepository priceChangeRepository;
    private final PurchaseMapper mapper;
    private final Clock clock;

    public PurchaseLedger(BookingCostInstallmentRepository installmentRepository,
                          SupplierPaymentAllocationRepository allocationRepository,
                          BookingCostPriceChangeRepository priceChangeRepository,
                          PurchaseMapper mapper,
                          Clock clock) {
        this.installmentRepository = installmentRepository;
        this.allocationRepository = allocationRepository;
        this.priceChangeRepository = priceChangeRepository;
        this.mapper = mapper;
        this.clock = clock;
    }

    public List<CostState> load(List<BookingCost> costs) {
        if (costs.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = costs.stream().map(BookingCost::getBookingCostId).toList();
        Map<UUID, List<BookingCostInstallment>> installments = installmentRepository.findByBookingCostIds(ids).stream()
                .collect(Collectors.groupingBy(i -> i.getBookingCost().getBookingCostId()));
        Map<UUID, List<SupplierPaymentAllocation>> allocations = allocationRepository.findByBookingCostIds(ids).stream()
                .collect(Collectors.groupingBy(a -> a.getInstallment().getBookingCostInstallmentId()));
        Map<UUID, List<BookingCostPriceChange>> priceChanges = priceChangeRepository.findByBookingCostIds(ids).stream()
                .collect(Collectors.groupingBy(p -> p.getBookingCost().getBookingCostId()));

        return costs.stream()
                .map(cost -> new CostState(cost,
                        installments.getOrDefault(cost.getBookingCostId(), List.of()).stream()
                                .sorted(Comparator.comparingInt(BookingCostInstallment::getSequence))
                                .map(i -> new InstallmentState(i,
                                        allocations.getOrDefault(i.getBookingCostInstallmentId(), List.of())))
                                .toList(),
                        priceChanges.getOrDefault(cost.getBookingCostId(), List.of())))
                .toList();
    }

    public CostState load(BookingCost cost) {
        return load(List.of(cost)).get(0);
    }

    public BookingCostDto toDto(CostState state) {
        LocalDate today = LocalDate.now(clock);
        List<InstallmentDto> installments = state.installments().stream()
                .map(i -> mapper.toDto(i.installment(), i.paid(), i.status(), i.isOverdue(today),
                        i.allocations().stream()
                                .sorted(Comparator.comparing(a -> a.getSupplierPayment().getCreatedAt(),
                                        Comparator.nullsLast(Comparator.naturalOrder())))
                                .map(mapper::toDto)
                                .toList()))
                .toList();
        return mapper.toDto(state.cost(), state.paid(), state.open(), installments,
                state.priceChanges().stream().map(mapper::toDto).toList());
    }
}
