package nl.puurkroatie.rds.purchase.service.impl;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.entity.Address;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.Supplier;
import nl.puurkroatie.rds.booking.entity.SupplierAddress;
import nl.puurkroatie.rds.booking.repository.SupplierAddressRepository;
import nl.puurkroatie.rds.common.ConflictException;
import nl.puurkroatie.rds.purchase.dto.PaymentBatchCreateDto;
import nl.puurkroatie.rds.purchase.dto.PaymentBatchDto;
import nl.puurkroatie.rds.purchase.dto.PaymentBatchItemDto;
import nl.puurkroatie.rds.purchase.dto.PaymentBatchListItemDto;
import nl.puurkroatie.rds.purchase.dto.PaymentBatchPaymentDto;
import nl.puurkroatie.rds.purchase.dto.PaymentBatchSkippedDto;
import nl.puurkroatie.rds.purchase.dto.PaymentMarkDto;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.entity.BookingCostInstallment;
import nl.puurkroatie.rds.purchase.entity.OrganizationBankAccount;
import nl.puurkroatie.rds.purchase.entity.PaymentBatch;
import nl.puurkroatie.rds.purchase.entity.PaymentBatchStatus;
import nl.puurkroatie.rds.purchase.entity.SupplierPayment;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentAllocation;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentStatus;
import nl.puurkroatie.rds.purchase.repository.BookingCostInstallmentRepository;
import nl.puurkroatie.rds.purchase.repository.BookingCostRepository;
import nl.puurkroatie.rds.purchase.repository.OrganizationBankAccountRepository;
import nl.puurkroatie.rds.purchase.repository.PaymentBatchRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentAllocationRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentRepository;
import nl.puurkroatie.rds.purchase.sepa.Countries;
import nl.puurkroatie.rds.purchase.sepa.SepaCountries;
import nl.puurkroatie.rds.purchase.sepa.Pain001Writer;
import nl.puurkroatie.rds.purchase.sepa.WorkingDays;
import nl.puurkroatie.rds.purchase.service.BatchCompletion;
import nl.puurkroatie.rds.purchase.service.BookerPayments;
import nl.puurkroatie.rds.purchase.service.CostState;
import nl.puurkroatie.rds.purchase.service.FourEyes;
import nl.puurkroatie.rds.purchase.service.PurchaseLock;
import nl.puurkroatie.rds.purchase.service.InstallmentState;
import nl.puurkroatie.rds.purchase.service.PaymentBatchService;
import nl.puurkroatie.rds.purchase.service.PurchaseAccess;
import nl.puurkroatie.rds.purchase.service.PurchaseLedger;
import nl.puurkroatie.rds.settings.service.OrganizationSettingsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class PaymentBatchServiceImpl implements PaymentBatchService {

    static final String APPROVE_AUTHORITY = "SUPPLIER_PAYMENT_APPROVE";
    /** Waarschuwen als het IBAN van een leverancier in deze periode is gewijzigd (§11.3). */
    private static final int IBAN_WARNING_DAYS = 30;
    private static final int REMITTANCE_LENGTH = 140;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private final PaymentBatchRepository batchRepository;
    private final SupplierPaymentRepository paymentRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;
    private final BookingCostInstallmentRepository installmentRepository;
    private final BookingCostRepository bookingCostRepository;
    private final OrganizationBankAccountRepository bankAccountRepository;
    private final SupplierAddressRepository supplierAddressRepository;
    private final OrganizationSettingsService settingsService;
    private final BookerPayments bookerPayments;
    private final PurchaseLedger ledger;
    private final PurchaseAccess access;
    private final FourEyes fourEyes;
    private final PurchaseLock lock;
    private final BatchCompletion batchCompletion;
    private final Clock clock;

    public PaymentBatchServiceImpl(PaymentBatchRepository batchRepository,
                                   SupplierPaymentRepository paymentRepository,
                                   SupplierPaymentAllocationRepository allocationRepository,
                                   BookingCostInstallmentRepository installmentRepository,
                                   BookingCostRepository bookingCostRepository,
                                   OrganizationBankAccountRepository bankAccountRepository,
                                   SupplierAddressRepository supplierAddressRepository,
                                   OrganizationSettingsService settingsService,
                                   BookerPayments bookerPayments,
                                   PurchaseLedger ledger,
                                   PurchaseAccess access,
                                   FourEyes fourEyes,
                                   PurchaseLock lock,
                                   BatchCompletion batchCompletion,
                                   Clock clock) {
        this.batchRepository = batchRepository;
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.installmentRepository = installmentRepository;
        this.bookingCostRepository = bookingCostRepository;
        this.bankAccountRepository = bankAccountRepository;
        this.supplierAddressRepository = supplierAddressRepository;
        this.settingsService = settingsService;
        this.bookerPayments = bookerPayments;
        this.ledger = ledger;
        this.access = access;
        this.fourEyes = fourEyes;
        this.lock = lock;
        this.batchCompletion = batchCompletion;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentBatchListItemDto> findAll() {
        List<PaymentBatch> batches = access.isAdmin() ? batchRepository.findAllWithAccount()
                : batchRepository.findByOrganization(TenantContext.getOrganizationId());
        if (batches.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<SupplierPayment>> payments = paymentRepository
                .findByBatchIds(batches.stream().map(PaymentBatch::getPaymentBatchId).toList()).stream()
                .collect(Collectors.groupingBy(p -> p.getPaymentBatch().getPaymentBatchId()));
        return batches.stream().map(b -> {
            List<SupplierPayment> list = payments.getOrDefault(b.getPaymentBatchId(), List.of());
            return new PaymentBatchListItemDto(b.getPaymentBatchId(), b.getPayUntilDate(), b.getExecutionDate(),
                    b.getBankAccount().getIban(), b.getStatus(), list.size(), total(list), b.getCreatedAt(),
                    b.getCreatedBy(), b.getApprovedAt(), b.getApprovedBy());
        }).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentBatchDto findById(UUID id) {
        PaymentBatch batch = batchRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Payment batch not found with id: " + id));
        access.verifyVisible(batch.getTenantOrganization(), "Payment batch", id);
        return toDto(batch);
    }

    @Override
    public PaymentBatchDto create(PaymentBatchCreateDto dto) {
        UUID organizationId = TenantContext.getOrganizationId();
        requirePayViaRds(organizationId);
        lock.lock(organizationId);
        OrganizationBankAccount account = bankAccount(organizationId, dto.organizationBankAccountId());
        LocalDate today = LocalDate.now(clock);
        LocalDate execution = dto.executionDate() != null ? dto.executionDate() : WorkingDays.next(today);
        if (execution.isBefore(today)) {
            throw new IllegalArgumentException("De uitvoeringsdatum ligt in het verleden");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        List<SupplierGroup> all = payableBySupplier(organizationId, dto.payUntilDate());
        List<SupplierGroup> groups = all.stream().filter(g -> skipReason(g, now) == null).toList();
        if (groups.isEmpty() && !all.isEmpty()) {
            throw new ConflictException("Er staat wel iets klaar, maar niets kan nu betaald worden: " + all.stream()
                    .map(g -> g.supplier().getName() + " (" + SKIP_TEXT.get(skipReason(g, now)) + ")")
                    .collect(Collectors.joining(", ")));
        }
        if (groups.isEmpty()) {
            throw new ConflictException("Er is niets te betalen tot en met " + dto.payUntilDate().format(DAY));
        }
        PaymentBatch batch = batchRepository.save(new PaymentBatch(dto.payUntilDate(), execution, account));
        for (SupplierGroup group : groups) {
            SupplierPayment payment = paymentRepository.save(SupplierPayment.prepared(batch, group.supplier(),
                    group.total(), endToEndId(), remittance(execution,
                            group.items().stream().map(InstallmentState::installment).toList())));
            group.items().forEach(item -> allocationRepository.save(
                    new SupplierPaymentAllocation(payment, item.installment(), item.payable())));
        }
        return toDto(batch);
    }

    @Override
    public PaymentBatchDto removeInstallment(UUID batchId, UUID paymentId, UUID installmentId) {
        PaymentBatch batch = draftBatch(batchId);
        SupplierPayment payment = paymentOf(batch, paymentId);
        List<SupplierPaymentAllocation> allocations = allocationRepository.findBySupplierPaymentId(paymentId);
        SupplierPaymentAllocation removed = allocations.stream()
                .filter(a -> a.getInstallment().getBookingCostInstallmentId().equals(installmentId))
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Installment " + installmentId + " is not in this payment"));
        List<SupplierPaymentAllocation> rest = allocations.stream().filter(a -> a != removed).toList();
        BigDecimal amount = rest.stream().map(SupplierPaymentAllocation::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (rest.isEmpty() || amount.signum() <= 0) {
            deletePayment(payment, allocations);
        } else {
            allocationRepository.delete(removed);
            paymentRepository.save(payment.withAmount(amount, remittance(batch.getExecutionDate(),
                    rest.stream().map(SupplierPaymentAllocation::getInstallment).toList())));
        }
        return toDto(batch);
    }

    @Override
    public PaymentBatchDto removePayment(UUID batchId, UUID paymentId) {
        PaymentBatch batch = draftBatch(batchId);
        SupplierPayment payment = paymentOf(batch, paymentId);
        deletePayment(payment, allocationRepository.findBySupplierPaymentId(paymentId));
        return toDto(batch);
    }

    @Override
    public PaymentBatchDto approve(UUID id) {
        PaymentBatch batch = draftBatch(id);
        if (paymentRepository.findByBatchId(id).isEmpty()) {
            throw new ConflictException("Deze betaalrun heeft geen overboekingen meer");
        }
        if (fourEyes.multipleApprovers(APPROVE_AUTHORITY)) {
            fourEyes.requireOtherPerson(batch.getCreatedBy(), "een betaalrun");
        }
        return toDto(batchRepository.save(batch.approved(LocalDateTime.now(clock), TenantContext.getAccountId())));
    }

    @Override
    public Pain001File pain001(UUID id) {
        PaymentBatch batch = editableBatch(id);
        String fileName = "betaalrun-" + batch.getExecutionDate() + ".xml";
        if (batch.getStatus() == PaymentBatchStatus.FILE_CREATED || batch.getStatus() == PaymentBatchStatus.COMPLETED) {
            return new Pain001File(batch.getPain001File(), fileName);
        }
        if (batch.getStatus() != PaymentBatchStatus.APPROVED) {
            throw new ConflictException("Het betaalbestand kan pas na goedkeuring worden gemaakt");
        }
        List<SupplierPayment> payments = paymentRepository.findByBatchId(id);
        Map<UUID, Pain001Writer.Address> addresses = addresses(payments.stream()
                .map(p -> p.getSupplier().getSupplierId()).toList());
        OrganizationBankAccount account = batch.getBankAccount();
        LocalDateTime now = LocalDateTime.now(clock);
        byte[] file = Pain001Writer.write(new Pain001Writer.Batch(
                "RDS" + batch.getPaymentBatchId().toString().replace("-", ""), now, batch.getExecutionDate(),
                account.getAccountHolder(), account.getIban(), account.getBic(),
                payments.stream().map(p -> new Pain001Writer.Transfer(p.getEndToEndId(), p.getAmount(),
                        p.getAccountHolderSnapshot(), p.getIbanSnapshot(), p.getBicSnapshot(),
                        addresses.get(p.getSupplier().getSupplierId()), p.getRemittanceInfo())).toList()));
        payments.forEach(p -> paymentRepository.save(p.withStatus(SupplierPaymentStatus.SENT, null, null)));
        batchRepository.save(batch.withFile(file, now, TenantContext.getAccountId()));
        return new Pain001File(file, fileName);
    }

    @Override
    public PaymentBatchDto cancel(UUID id) {
        PaymentBatch batch = editableBatch(id);
        if (batch.getStatus() == PaymentBatchStatus.COMPLETED || batch.getStatus() == PaymentBatchStatus.CANCELLED) {
            throw new ConflictException("Deze betaalrun is al afgerond of geannuleerd");
        }
        if (batch.getStatus() == PaymentBatchStatus.FILE_CREATED) {
            // Het bestand kan al bij de bank liggen: annuleren zou de termijnen vrijgeven voor een tweede betaling.
            throw new ConflictException("Het betaalbestand is al gemaakt en kan al bij de bank zijn. Zet de overboekingen"
                    + " die de bank niet heeft uitgevoerd op mislukt, of lees het bankafschrift in");
        }
        List<SupplierPayment> payments = paymentRepository.findByBatchId(id);
        if (payments.stream().anyMatch(p -> p.getStatus() == SupplierPaymentStatus.PAID)) {
            throw new ConflictException("Er zijn al overboekingen uit deze betaalrun betaald; zet de rest op mislukt");
        }
        payments.stream().filter(SupplierPayment::isPending).forEach(p -> paymentRepository.save(
                p.withStatus(SupplierPaymentStatus.FAILED, null, "Betaalrun geannuleerd")));
        return toDto(batchRepository.save(batch.withStatus(PaymentBatchStatus.CANCELLED)));
    }

    @Override
    public PaymentBatchDto markPaid(UUID batchId, UUID paymentId, PaymentMarkDto dto) {
        PaymentBatch batch = sentBatch(batchId);
        SupplierPayment payment = sentPayment(batch, paymentId);
        paymentRepository.save(payment.withStatus(SupplierPaymentStatus.PAID, paidOn(batch, dto), note(dto)));
        return toDto(completeIfDone(batch));
    }

    @Override
    public PaymentBatchDto markFailed(UUID batchId, UUID paymentId, PaymentMarkDto dto) {
        PaymentBatch batch = sentBatch(batchId);
        SupplierPayment payment = sentPayment(batch, paymentId);
        paymentRepository.save(payment.withStatus(SupplierPaymentStatus.FAILED, null, note(dto)));
        return toDto(completeIfDone(batch));
    }

    @Override
    public PaymentBatchDto markAllPaid(UUID batchId, PaymentMarkDto dto) {
        PaymentBatch batch = sentBatch(batchId);
        paymentRepository.findByBatchId(batchId).stream()
                .filter(p -> p.getStatus() == SupplierPaymentStatus.SENT)
                .forEach(p -> paymentRepository.save(p.withStatus(SupplierPaymentStatus.PAID, paidOn(batch, dto), note(dto))));
        return toDto(completeIfDone(batch));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Verzamelen
    // ---------------------------------------------------------------------------------------------------------------

    /** Wat één leverancier tot de datum krijgt: vrijgegeven, vervallen termijnen met nog iets te betalen. */
    private record SupplierGroup(Supplier supplier, List<InstallmentState> items) {
        BigDecimal total() {
            return items.stream().map(InstallmentState::payable).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    private List<SupplierGroup> payableBySupplier(UUID organizationId, LocalDate payUntil) {
        List<BookingCostInstallment> installments = installmentRepository.findPayable(organizationId, payUntil);
        if (installments.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<SupplierPaymentAllocation>> allocations = allocationRepository
                .findByInstallmentIds(installments.stream().map(BookingCostInstallment::getBookingCostInstallmentId).toList())
                .stream()
                .collect(Collectors.groupingBy(a -> a.getInstallment().getBookingCostInstallmentId()));
        Map<UUID, SupplierGroup> groups = new LinkedHashMap<>();
        for (BookingCostInstallment installment : installments) {
            InstallmentState state = new InstallmentState(installment,
                    allocations.getOrDefault(installment.getBookingCostInstallmentId(), List.of()));
            if (state.payable().signum() == 0) {
                continue;
            }
            Supplier supplier = installment.getBookingCost().getSupplier();
            groups.computeIfAbsent(supplier.getSupplierId(), k -> new SupplierGroup(supplier, new ArrayList<>()))
                    .items().add(state);
        }
        return groups.values().stream()
                .sorted(Comparator.comparing(g -> g.supplier().getName(), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Waarom een leverancier niet in de run komt, in gewone taal (voor de melding als er niets overblijft). */
    private static final Map<String, String> SKIP_TEXT = Map.of(
            "non_euro", "betaalt niet in euro's",
            "no_iban", "geen IBAN bekend",
            "non_sepa", "IBAN buiten het SEPA-gebied",
            "iban_waiting", "IBAN net gewijzigd, wacht nog",
            "credit_balance", "er staat een tegoed open");

    private static String skipReason(SupplierGroup group, LocalDateTime now) {
        Supplier supplier = group.supplier();
        if (supplier.isNonEuro()) {
            return "non_euro";
        }
        if (supplier.getIban() == null) {
            return "no_iban";
        }
        if (!SepaCountries.isSepaIban(supplier.getIban())) {
            return "non_sepa";
        }
        if (supplier.getBankEffectiveFrom() != null && supplier.getBankEffectiveFrom().isAfter(now)) {
            return "iban_waiting";
        }
        if (group.total().signum() <= 0) {
            return "credit_balance";
        }
        return null;
    }

    /**
     * De omschrijving van een overboeking (§7.2): de referenties van de leverancier, of anders onze boekingsnummers.
     * Passen ze niet allemaal in 140 tekens, dan staan de eerste erin.
     */
    static String remittance(LocalDate executionDate, Collection<BookingCostInstallment> installments) {
        Set<String> references = new LinkedHashSet<>();
        for (BookingCostInstallment installment : installments) {
            BookingCost cost = installment.getBookingCost();
            String reference = cost.getSupplierReference() != null ? cost.getSupplierReference()
                    : cost.getBooking() != null ? cost.getBooking().getBookingNumber() : cost.getDescription();
            if (reference != null && !reference.isBlank()) {
                references.add(reference.strip());
            }
        }
        StringBuilder text = new StringBuilder("RDS betaalrun ").append(executionDate.format(DAY));
        if (!references.isEmpty()) {
            text.append(" ref");
        }
        for (String reference : references) {
            if (text.length() + 1 + reference.length() > REMITTANCE_LENGTH) {
                break;
            }
            text.append(' ').append(reference);
        }
        return text.toString();
    }

    /** Uniek betaalkenmerk van 35 tekens (het maximum in pain.001). */
    private static String endToEndId() {
        return "RDS" + UUID.randomUUID().toString().replace("-", "").toUpperCase();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Weergave
    // ---------------------------------------------------------------------------------------------------------------

    private PaymentBatchDto toDto(PaymentBatch batch) {
        UUID batchId = batch.getPaymentBatchId();
        LocalDateTime now = LocalDateTime.now(clock);
        List<SupplierPayment> payments = paymentRepository.findByBatchId(batchId);
        Map<UUID, List<SupplierPaymentAllocation>> allocations = allocationRepository.findByBatchId(batchId).stream()
                .collect(Collectors.groupingBy(a -> a.getSupplierPayment().getSupplierPaymentId()));
        Set<UUID> red = coverageRed(allocations.values().stream().flatMap(List::stream)
                .filter(a -> a.getSupplierPayment().isPending()).toList());

        List<PaymentBatchPaymentDto> paymentDtos = payments.stream().map(p -> {
            Supplier supplier = p.getSupplier();
            List<PaymentBatchItemDto> items = allocations.getOrDefault(p.getSupplierPaymentId(), List.of()).stream()
                    .sorted(Comparator.comparing(a -> a.getInstallment().getDueDate()))
                    .map(a -> {
                        BookingCostInstallment i = a.getInstallment();
                        BookingCost cost = i.getBookingCost();
                        Booking booking = cost.getBooking();
                        UUID bookingId = booking == null ? null : booking.getBookingId();
                        return new PaymentBatchItemDto(i.getBookingCostInstallmentId(), cost.getBookingCostId(),
                                bookingId, booking == null ? null : booking.getBookingNumber(), cost.getDescription(),
                                cost.getSupplierReference(), i.getKind(), i.getDueDate(), a.getAmount(),
                                bookingId != null && red.contains(bookingId) && p.isPending());
                    })
                    .toList();
            boolean recentlyChanged = supplier.getBankEffectiveFrom() != null
                    && supplier.getBankEffectiveFrom().isAfter(now.minusDays(IBAN_WARNING_DAYS));
            return new PaymentBatchPaymentDto(p.getSupplierPaymentId(), supplier.getSupplierId(), supplier.getName(),
                    p.getIbanSnapshot(), p.getAccountHolderSnapshot(), p.getAmount(), p.getStatus(), p.getPaymentDate(),
                    p.getEndToEndId(), p.getRemittanceInfo(), recentlyChanged, items);
        }).toList();

        List<PaymentBatchSkippedDto> skipped = batch.getStatus() != PaymentBatchStatus.DRAFT ? List.of()
                : payableBySupplier(batch.getTenantOrganization(), batch.getPayUntilDate()).stream()
                .map(g -> {
                    String reason = skipReason(g, now);
                    return reason == null ? null : new PaymentBatchSkippedDto(g.supplier().getSupplierId(),
                            g.supplier().getName(), g.total(), reason);
                })
                .filter(Objects::nonNull)
                .toList();

        OrganizationBankAccount account = batch.getBankAccount();
        boolean secondPerson = batch.getStatus() == PaymentBatchStatus.DRAFT && fourEyes.multipleApprovers(APPROVE_AUTHORITY);
        return new PaymentBatchDto(batchId, batch.getPayUntilDate(), batch.getExecutionDate(),
                account.getOrganizationBankAccountId(), account.getIban(), account.getAccountHolder(), batch.getStatus(),
                total(payments.stream().filter(p -> p.getStatus() != SupplierPaymentStatus.FAILED).toList()),
                paymentDtos, skipped, secondPerson, batch.getCreatedAt(), batch.getCreatedBy(), batch.getApprovedAt(),
                batch.getApprovedBy(), batch.getFileCreatedAt(), batch.getFileCreatedBy());
    }

    /**
     * Boekingen die met deze run op rood komen in de dekking (§12.4): aan leveranciers betaald plus wat deze run
     * overmaakt is meer dan wat de boeker betaalde.
     */
    private Set<UUID> coverageRed(List<SupplierPaymentAllocation> pendingAllocations) {
        Map<UUID, BigDecimal> inRun = new HashMap<>();
        for (SupplierPaymentAllocation a : pendingAllocations) {
            Booking booking = a.getInstallment().getBookingCost().getBooking();
            if (booking != null) {
                inRun.merge(booking.getBookingId(), a.getAmount(), BigDecimal::add);
            }
        }
        return inRun.entrySet().stream()
                .filter(e -> e.getValue().signum() > 0)
                .filter(e -> {
                    BigDecimal paid = ledger.load(bookingCostRepository.findByBookingId(e.getKey())).stream()
                            .map(CostState::paid).reduce(BigDecimal.ZERO, BigDecimal::add);
                    return bookerPayments.received(e.getKey()).compareTo(paid.add(e.getValue())) < 0;
                })
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    /** Het adres gaat alleen mee als het gestructureerd bekend is: plaats en een herkenbaar land (§7.5). */
    private Map<UUID, Pain001Writer.Address> addresses(List<UUID> supplierIds) {
        Map<UUID, Pain001Writer.Address> result = new HashMap<>();
        if (supplierIds.isEmpty()) {
            return result;
        }
        for (SupplierAddress link : supplierAddressRepository.findBySupplierSupplierIdIn(supplierIds)) {
            Address address = link.getAddress();
            String country = Countries.isoCode(address.getCountry());
            if (address.getCity() == null || address.getCity().isBlank() || country == null) {
                continue;
            }
            String number = address.getHousenumber() == null ? null
                    : address.getHousenumber() + (address.getHousenumberAddition() == null ? "" : address.getHousenumberAddition());
            result.putIfAbsent(link.getSupplier().getSupplierId(), new Pain001Writer.Address(address.getStreet(), number,
                    address.getPostalcode(), address.getCity(), country));
        }
        return result;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hulp
    // ---------------------------------------------------------------------------------------------------------------

    private void requirePayViaRds(UUID organizationId) {
        if (organizationId == null || !settingsService.forOrganization(organizationId).isPayViaRds()) {
            throw new ConflictException("Betalen via RDS staat uit voor deze organisatie");
        }
    }

    private OrganizationBankAccount bankAccount(UUID organizationId, UUID accountId) {
        if (accountId != null) {
            OrganizationBankAccount account = bankAccountRepository.findById(accountId)
                    .orElseThrow(() -> new EntityNotFoundException("Bank account not found with id: " + accountId));
            access.verifyOrganization(account.getTenantOrganization());
            return account;
        }
        return bankAccountRepository.findByTenantOrganizationOrderByIsDefaultDescIbanAsc(organizationId).stream()
                .findFirst()
                .orElseThrow(() -> new ConflictException("Leg eerst een betaalrekening vast"));
    }

    /** Eerst het slot van de organisatie (tegen dubbel toewijzen), dan de betaalrun lezen zoals ze nu is. */
    private PaymentBatch editableBatch(UUID id) {
        lock.lock(batchRepository.findOrganizationId(id)
                .orElseThrow(() -> new EntityNotFoundException("Payment batch not found with id: " + id)));
        PaymentBatch batch = batchRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Payment batch not found with id: " + id));
        access.verifyOrganization(batch.getTenantOrganization());
        requirePayViaRds(batch.getTenantOrganization());
        return batch;
    }

    private PaymentBatch draftBatch(UUID id) {
        PaymentBatch batch = editableBatch(id);
        if (batch.getStatus() != PaymentBatchStatus.DRAFT) {
            throw new ConflictException("Alleen een betaalrun in concept kan nog veranderen of worden goedgekeurd");
        }
        return batch;
    }

    private PaymentBatch sentBatch(UUID id) {
        PaymentBatch batch = editableBatch(id);
        if (batch.getStatus() != PaymentBatchStatus.FILE_CREATED) {
            throw new ConflictException("Overboekingen gaan pas op betaald als het betaalbestand gemaakt is");
        }
        return batch;
    }

    private SupplierPayment paymentOf(PaymentBatch batch, UUID paymentId) {
        SupplierPayment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new EntityNotFoundException("Supplier payment not found with id: " + paymentId));
        if (payment.getPaymentBatch() == null
                || !payment.getPaymentBatch().getPaymentBatchId().equals(batch.getPaymentBatchId())) {
            throw new EntityNotFoundException("Supplier payment " + paymentId + " is not in this payment run");
        }
        return payment;
    }

    private SupplierPayment sentPayment(PaymentBatch batch, UUID paymentId) {
        SupplierPayment payment = paymentOf(batch, paymentId);
        if (payment.getStatus() != SupplierPaymentStatus.SENT) {
            throw new ConflictException("Deze overboeking is al betaald of mislukt");
        }
        return payment;
    }

    private void deletePayment(SupplierPayment payment, List<SupplierPaymentAllocation> allocations) {
        allocationRepository.deleteAll(allocations);
        paymentRepository.delete(payment);
        paymentRepository.flush();
    }

    private PaymentBatch completeIfDone(PaymentBatch batch) {
        return batchCompletion.update(batch);
    }

    private static LocalDate paidOn(PaymentBatch batch, PaymentMarkDto dto) {
        return dto != null && dto.paymentDate() != null ? dto.paymentDate() : batch.getExecutionDate();
    }

    private static String note(PaymentMarkDto dto) {
        return dto == null || dto.note() == null || dto.note().isBlank() ? null : dto.note().strip();
    }

    private static BigDecimal total(List<SupplierPayment> payments) {
        return payments.stream().map(SupplierPayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
