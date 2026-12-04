package nl.puurkroatie.rds.purchase.service.impl;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.Supplier;
import nl.puurkroatie.rds.booking.repository.SupplierRepository;
import nl.puurkroatie.rds.common.ConflictException;
import nl.puurkroatie.rds.purchase.dto.BankStatementResultDto;
import nl.puurkroatie.rds.purchase.dto.BankTransactionDto;
import nl.puurkroatie.rds.purchase.dto.BankTransactionLinkDto;
import nl.puurkroatie.rds.purchase.dto.LinkSuggestionDto;
import nl.puurkroatie.rds.purchase.dto.LinkableInstallmentDto;
import nl.puurkroatie.rds.purchase.entity.BankTransaction;
import nl.puurkroatie.rds.purchase.entity.BankTransactionMatch;
import nl.puurkroatie.rds.purchase.entity.BookingCost;
import nl.puurkroatie.rds.purchase.entity.BookingCostInstallment;
import nl.puurkroatie.rds.purchase.entity.OrganizationBankAccount;
import nl.puurkroatie.rds.purchase.entity.PaymentBatch;
import nl.puurkroatie.rds.purchase.entity.PurchaseInvoice;
import nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceLine;
import nl.puurkroatie.rds.purchase.entity.PurchaseMethod;
import nl.puurkroatie.rds.purchase.entity.SupplierPayment;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentAllocation;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentMethod;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentStatus;
import nl.puurkroatie.rds.purchase.repository.BankTransactionRepository;
import nl.puurkroatie.rds.purchase.repository.BookingCostInstallmentRepository;
import nl.puurkroatie.rds.purchase.repository.OrganizationBankAccountRepository;
import nl.puurkroatie.rds.purchase.repository.PurchaseInvoiceLineRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentAllocationRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentRepository;
import nl.puurkroatie.rds.purchase.sepa.Camt053Reader;
import nl.puurkroatie.rds.purchase.service.BankStatementService;
import nl.puurkroatie.rds.purchase.service.BatchCompletion;
import nl.puurkroatie.rds.purchase.service.CostState;
import nl.puurkroatie.rds.purchase.service.InstallmentState;
import nl.puurkroatie.rds.purchase.service.PurchaseAccess;
import nl.puurkroatie.rds.purchase.service.PurchaseLedger;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
public class BankStatementServiceImpl implements BankStatementService {

    private static final String EURO = "EUR";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    /** Een factuurnummer korter dan dit zoeken we niet in de omschrijving: te veel toevallige treffers. */
    private static final int MIN_INVOICE_NUMBER_LENGTH = 4;
    private static final int MAX_SUGGESTIONS = 5;

    private final BankTransactionRepository transactionRepository;
    private final SupplierPaymentRepository paymentRepository;
    private final SupplierPaymentAllocationRepository allocationRepository;
    private final BookingCostInstallmentRepository installmentRepository;
    private final PurchaseInvoiceLineRepository invoiceLineRepository;
    private final OrganizationBankAccountRepository bankAccountRepository;
    private final SupplierRepository supplierRepository;
    private final PurchaseLedger ledger;
    private final PurchaseAccess access;
    private final BatchCompletion batchCompletion;
    private final Clock clock;

    public BankStatementServiceImpl(BankTransactionRepository transactionRepository,
                                    SupplierPaymentRepository paymentRepository,
                                    SupplierPaymentAllocationRepository allocationRepository,
                                    BookingCostInstallmentRepository installmentRepository,
                                    PurchaseInvoiceLineRepository invoiceLineRepository,
                                    OrganizationBankAccountRepository bankAccountRepository,
                                    SupplierRepository supplierRepository,
                                    PurchaseLedger ledger,
                                    PurchaseAccess access,
                                    BatchCompletion batchCompletion,
                                    Clock clock) {
        this.transactionRepository = transactionRepository;
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.installmentRepository = installmentRepository;
        this.invoiceLineRepository = invoiceLineRepository;
        this.bankAccountRepository = bankAccountRepository;
        this.supplierRepository = supplierRepository;
        this.ledger = ledger;
        this.access = access;
        this.batchCompletion = batchCompletion;
        this.clock = clock;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Inlezen en automatisch koppelen
    // ---------------------------------------------------------------------------------------------------------------

    @Override
    public BankStatementResultDto upload(String fileName, byte[] content) {
        UUID organizationId = organization();
        List<Camt053Reader.Statement> statements = Camt053Reader.read(content);
        verifyOwnAccounts(organizationId, statements);

        List<Camt053Reader.Entry> entries = statements.stream().flatMap(s -> s.entries().stream()).toList();
        Set<String> existing = new HashSet<>(entries.isEmpty() ? List.of()
                : transactionRepository.findExistingReferences(organizationId,
                        entries.stream().map(Camt053Reader.Entry::bankReference).collect(Collectors.toSet())));
        Set<String> endToEndIds = entries.stream().map(Camt053Reader.Entry::endToEndId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<String, SupplierPayment> payments = endToEndIds.isEmpty() ? Map.of()
                : paymentRepository.findByEndToEndIds(organizationId, endToEndIds).stream()
                .collect(Collectors.toMap(SupplierPayment::getEndToEndId, Function.identity()));

        LocalDateTime now = LocalDateTime.now(clock);
        String name = fileName == null || fileName.isBlank() ? null : fileName.strip();
        int alreadyImported = 0;
        int skipped = 0;
        int paid = 0;
        int reversed = 0;
        int toLink = 0;
        int confirmed = 0;
        List<String> reversedSuppliers = new ArrayList<>();
        Map<UUID, PaymentBatch> touchedBatches = new LinkedHashMap<>();
        Set<String> seenNow = new HashSet<>();

        for (Camt053Reader.Statement statement : statements) {
            for (Camt053Reader.Entry entry : statement.entries()) {
                if (existing.contains(entry.bankReference()) || !seenNow.add(entry.bankReference())) {
                    alreadyImported++;
                    continue;
                }
                SupplierPayment payment = entry.endToEndId() == null ? null : payments.get(entry.endToEndId());
                boolean euro = entry.currency() == null || EURO.equalsIgnoreCase(entry.currency());
                boolean returned = !entry.isDebit() || entry.reversal();
                if (!euro || (returned && payment == null)) {
                    skipped++;                      // ontvangsten van boekers lopen via Mollie; RDS kent alleen euro's
                    continue;
                }
                BankTransaction transaction = transactionRepository.save(new BankTransaction(statement.accountIban(),
                        entry.bookingDate(), entry.amount(), entry.counterpartyIban(), entry.counterpartyName(),
                        entry.description(), entry.endToEndId(), entry.bankReference(), name));
                if (payment == null) {
                    toLink++;
                    continue;
                }
                if (returned) {
                    if (payment.getStatus() == SupplierPaymentStatus.SENT || payment.getStatus() == SupplierPaymentStatus.PAID) {
                        payment = paymentRepository.save(payment.withStatus(SupplierPaymentStatus.FAILED, null,
                                "Teruggeboekt door de bank op " + entry.bookingDate().format(DAY)));
                        payments.put(payment.getEndToEndId(), payment);
                        reversed++;
                        reversedSuppliers.add(payment.getSupplier().getName());
                    }
                    transactionRepository.save(transaction.matched(payment, BankTransactionMatch.REVERSAL, now, null));
                } else if (payment.getAmount().compareTo(entry.amount().negate()) == 0
                        && (payment.getStatus() == SupplierPaymentStatus.SENT || payment.getStatus() == SupplierPaymentStatus.PAID)) {
                    if (payment.getStatus() == SupplierPaymentStatus.SENT) {
                        payment = paymentRepository.save(payment.withStatus(SupplierPaymentStatus.PAID, entry.bookingDate(), null));
                        payments.put(payment.getEndToEndId(), payment);
                        paid++;
                    } else {
                        confirmed++;
                    }
                    transactionRepository.save(transaction.matched(payment, BankTransactionMatch.AUTOMATIC, now, null));
                } else {
                    toLink++;                       // ander bedrag of al mislukt: een medewerker kijkt ernaar
                    continue;
                }
                if (payment.getPaymentBatch() != null) {
                    touchedBatches.putIfAbsent(payment.getPaymentBatch().getPaymentBatchId(), payment.getPaymentBatch());
                }
            }
        }
        touchedBatches.values().forEach(batchCompletion::update);
        return new BankStatementResultDto(name, statements.stream().map(Camt053Reader.Statement::accountIban).distinct().toList(),
                entries.size(), alreadyImported, skipped, paid, confirmed, reversed, toLink, reversedSuppliers);
    }

    /** Het afschrift moet van een eigen betaalrekening zijn, als de organisatie die heeft vastgelegd. */
    private void verifyOwnAccounts(UUID organizationId, List<Camt053Reader.Statement> statements) {
        Set<String> own = bankAccountRepository.findByTenantOrganizationOrderByIsDefaultDescIbanAsc(organizationId).stream()
                .map(OrganizationBankAccount::getIban)
                .collect(Collectors.toSet());
        if (own.isEmpty()) {
            return;
        }
        for (Camt053Reader.Statement statement : statements) {
            if (!own.contains(statement.accountIban())) {
                throw new IllegalArgumentException("Dit afschrift is van rekening " + statement.accountIban()
                        + ", maar die staat niet bij de betaalrekeningen van de organisatie");
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Nog te koppelen
    // ---------------------------------------------------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<BankTransactionDto> open(boolean includeIgnored) {
        UUID organizationId = organization();
        List<BankTransaction> transactions = transactionRepository.findOpen(organizationId, includeIgnored);
        if (transactions.isEmpty()) {
            return List.of();
        }
        Suggestions suggestions = new Suggestions(organizationId);
        return transactions.stream()
                .map(t -> t.isIgnored() || !t.isDebit() ? toDto(t, null, List.of()) : toDto(t,
                        suggestions.supplierFor(t), suggestions.forTransaction(t)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BankTransactionDto> handled() {
        return transactionRepository.findRecentHandled(organization()).stream()
                .map(t -> toDto(t, t.getSupplierPayment() == null ? null : t.getSupplierPayment().getSupplier(), List.of()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countOpen() {
        UUID organizationId = TenantContext.getOrganizationId();
        return organizationId == null ? 0 : transactionRepository.countOpen(organizationId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LinkableInstallmentDto> linkable(UUID bankTransactionId, UUID supplierId) {
        BankTransaction transaction = transaction(bankTransactionId);
        UUID organizationId = transaction.getTenantOrganization();
        return payableStates(organizationId, supplierId).stream()
                .map(state -> {
                    BookingCostInstallment i = state.installment();
                    BookingCost cost = i.getBookingCost();
                    Booking booking = cost.getBooking();
                    return new LinkableInstallmentDto(i.getBookingCostInstallmentId(), cost.getBookingCostId(),
                            booking == null ? null : booking.getBookingId(), booking == null ? null : booking.getBookingNumber(),
                            cost.getDescription(), cost.getSupplierReference(), i.getKind(), i.getDueDate(), i.getAmount(),
                            state.payable(), i.getReleasedAt() != null);
                })
                .toList();
    }

    @Override
    public BankTransactionDto link(UUID bankTransactionId, BankTransactionLinkDto dto) {
        BankTransaction transaction = openDebit(bankTransactionId);
        boolean toPayment = dto.supplierPaymentId() != null;
        boolean toInstallments = dto.installmentIds() != null && !dto.installmentIds().isEmpty();
        if (toPayment == toInstallments) {
            throw new IllegalArgumentException("Kies een overboeking uit een betaalrun of termijnen, niet allebei");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        UUID accountId = TenantContext.getAccountId();
        SupplierPayment payment;
        BankTransactionMatch type;
        if (toPayment) {
            payment = paymentRepository.findById(dto.supplierPaymentId())
                    .orElseThrow(() -> new EntityNotFoundException("Supplier payment not found with id: " + dto.supplierPaymentId()));
            access.verifyOrganization(payment.getTenantOrganization());
            if (payment.getStatus() != SupplierPaymentStatus.SENT) {
                throw new ConflictException("Deze overboeking is niet (meer) verstuurd: ze is al betaald of mislukt");
            }
            if (payment.getAmount().compareTo(transaction.getAmount().negate()) != 0) {
                throw new ConflictException("Het bedrag van de afschrijving is niet gelijk aan de overboeking");
            }
            payment = paymentRepository.save(payment.withStatus(SupplierPaymentStatus.PAID, transaction.getBookingDate(), null));
            type = BankTransactionMatch.PAYMENT;
        } else {
            payment = payInstallments(transaction, dto.installmentIds());
            type = BankTransactionMatch.INSTALLMENTS;
        }
        BankTransaction saved = transactionRepository.save(transaction.matched(payment, type, now, accountId));
        if (payment.getPaymentBatch() != null) {
            batchCompletion.update(payment.getPaymentBatch());
        }
        return toDto(saved, payment.getSupplier(), List.of());
    }

    /**
     * Een betaling maken voor de afschrijving en die verdelen over de gekozen termijnen, op volgorde: elk termijn krijgt
     * wat er nog op te betalen is, het laatste eventueel een deel. Het bedrag moet precies opgaan.
     */
    private SupplierPayment payInstallments(BankTransaction transaction, List<UUID> installmentIds) {
        if (new HashSet<>(installmentIds).size() != installmentIds.size()) {
            throw new IllegalArgumentException("Een termijn staat er twee keer in");
        }
        List<BookingCostInstallment> installments = installmentRepository.findAllById(installmentIds);
        if (installments.size() != installmentIds.size()) {
            throw new EntityNotFoundException("Niet alle termijnen bestaan");
        }
        Map<UUID, BookingCostInstallment> byId = installments.stream()
                .collect(Collectors.toMap(BookingCostInstallment::getBookingCostInstallmentId, Function.identity()));
        Supplier supplier = null;
        for (BookingCostInstallment installment : installments) {
            access.verifyOrganization(installment.getTenantOrganization());
            BookingCost cost = installment.getBookingCost();
            if (cost.getPurchaseMethod() != PurchaseMethod.ON_ACCOUNT || installment.isCancelled()) {
                throw new ConflictException("Alleen termijnen van inkoop op rekening die niet vervallen zijn, kunnen betaald worden");
            }
            if (supplier != null && !supplier.getSupplierId().equals(cost.getSupplier().getSupplierId())) {
                throw new IllegalArgumentException("Alle termijnen moeten van dezelfde leverancier zijn");
            }
            supplier = cost.getSupplier();
        }
        Map<UUID, InstallmentState> states = states(installments);

        BigDecimal remaining = transaction.getAmount().negate();
        Map<BookingCostInstallment, BigDecimal> split = new LinkedHashMap<>();
        for (UUID id : installmentIds) {
            InstallmentState state = states.get(id);
            BigDecimal payable = state.payable();
            if (payable.signum() <= 0) {
                throw new ConflictException("Een gekozen termijn is al betaald of zit in een betaalrun");
            }
            if (remaining.signum() <= 0) {
                throw new ConflictException("Er zijn meer termijnen gekozen dan het bedrag van de afschrijving dekt");
            }
            BigDecimal part = payable.min(remaining);
            split.put(byId.get(id), part);
            remaining = remaining.subtract(part);
        }
        if (remaining.signum() != 0) {
            throw new ConflictException("De afschrijving is € " + remaining.toPlainString()
                    + " meer dan er op de gekozen termijnen openstaat");
        }
        SupplierPayment payment = paymentRepository.save(SupplierPayment.paid(supplier, SupplierPaymentMethod.TRANSFER,
                transaction.getAmount().negate(), transaction.getBookingDate(), "Gekoppeld aan het bankafschrift"));
        split.forEach((installment, amount) -> allocationRepository.save(
                new SupplierPaymentAllocation(payment, installment, amount)));
        return payment;
    }

    @Override
    public BankTransactionDto unlink(UUID bankTransactionId) {
        BankTransaction transaction = transaction(bankTransactionId);
        access.verifyOrganization(transaction.getTenantOrganization());
        BankTransactionMatch type = transaction.getMatchType();
        if (type == null) {
            throw new ConflictException("Deze regel is niet gekoppeld");
        }
        if (type == BankTransactionMatch.REVERSAL) {
            throw new ConflictException("Een terugboeking kan niet worden losgekoppeld");
        }
        SupplierPayment payment = transaction.getSupplierPayment();
        BankTransaction saved = transactionRepository.save(transaction.unmatched());
        if (payment != null && type == BankTransactionMatch.INSTALLMENTS) {
            allocationRepository.deleteAll(allocationRepository.findBySupplierPaymentId(payment.getSupplierPaymentId()));
            paymentRepository.delete(payment);
            paymentRepository.flush();
        } else if (payment != null && payment.getStatus() == SupplierPaymentStatus.PAID) {
            PaymentBatch batch = payment.getPaymentBatch();
            paymentRepository.save(payment.withStatus(SupplierPaymentStatus.SENT,
                    batch == null ? null : batch.getExecutionDate(), null));
            if (batch != null) {
                batchCompletion.update(batch);
            }
        }
        return toDto(saved, null, List.of());
    }

    @Override
    public BankTransactionDto ignore(UUID bankTransactionId, boolean ignored) {
        BankTransaction transaction = transaction(bankTransactionId);
        access.verifyOrganization(transaction.getTenantOrganization());
        if (transaction.getMatchType() != null) {
            throw new ConflictException("Deze regel is al gekoppeld; koppel hem eerst los");
        }
        BankTransaction saved = transactionRepository.save(
                transaction.withIgnored(ignored, LocalDateTime.now(clock), TenantContext.getAccountId()));
        return toDto(saved, null, List.of());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Voorstellen
    // ---------------------------------------------------------------------------------------------------------------

    /** Alles wat nodig is voor voorstellen, één keer geladen voor de hele lijst. */
    private final class Suggestions {

        private final List<SupplierPayment> sent;
        private final Map<String, Supplier> suppliersByIban;
        private final List<InvoiceOpen> invoices;

        Suggestions(UUID organizationId) {
            this.sent = paymentRepository.findSent(organizationId);
            this.suppliersByIban = supplierRepository.findByTenantOrganization(organizationId).stream()
                    .filter(s -> s.getIban() != null)
                    .collect(Collectors.toMap(Supplier::getIban, Function.identity(), (a, b) -> a));
            this.invoices = openInvoices(organizationId);
        }

        Supplier supplierFor(BankTransaction transaction) {
            return transaction.getCounterpartyIban() == null ? null : suppliersByIban.get(transaction.getCounterpartyIban());
        }

        List<LinkSuggestionDto> forTransaction(BankTransaction transaction) {
            BigDecimal amount = transaction.getAmount().negate();
            String iban = transaction.getCounterpartyIban();
            String description = transaction.getDescription() == null ? ""
                    : transaction.getDescription().toUpperCase(Locale.ROOT);
            List<LinkSuggestionDto> result = new ArrayList<>();
            sent.stream()
                    .filter(p -> p.getAmount().compareTo(amount) == 0)
                    .sorted(Comparator.comparing((SupplierPayment p) -> !Objects.equals(p.getIbanSnapshot(), iban)))
                    .forEach(p -> result.add(new LinkSuggestionDto(LinkSuggestionDto.Kind.PAYMENT,
                            p.getSupplier().getSupplierId(), p.getSupplier().getName(), p.getAmount(),
                            p.getSupplierPaymentId(), p.getPaymentBatch().getPaymentBatchId(),
                            p.getPaymentBatch().getExecutionDate(), null, null, List.of())));
            for (InvoiceOpen invoice : invoices) {
                Supplier supplier = invoice.invoice().getSupplier();
                boolean ibanMatches = iban != null && iban.equals(supplier.getIban());
                String number = invoice.invoice().getInvoiceNumber().toUpperCase(Locale.ROOT);
                boolean numberInText = number.length() >= MIN_INVOICE_NUMBER_LENGTH && description.contains(number);
                if (invoice.payable().compareTo(amount) == 0 && (ibanMatches || numberInText)) {
                    result.add(new LinkSuggestionDto(LinkSuggestionDto.Kind.INVOICE, supplier.getSupplierId(),
                            supplier.getName(), invoice.payable(), null, null, null,
                            invoice.invoice().getPurchaseInvoiceId(), invoice.invoice().getInvoiceNumber(),
                            invoice.installmentIds()));
                }
            }
            return result.size() > MAX_SUGGESTIONS ? result.subList(0, MAX_SUGGESTIONS) : result;
        }
    }

    /** Een goedgekeurde factuur met wat er op haar vrijgegeven termijnen nog te betalen is. */
    private record InvoiceOpen(PurchaseInvoice invoice, BigDecimal payable, List<UUID> installmentIds) {
    }

    private List<InvoiceOpen> openInvoices(UUID organizationId) {
        List<PurchaseInvoiceLine> lines = invoiceLineRepository.findApprovedLines(organizationId).stream()
                .filter(l -> l.getBookingCost() != null)
                .toList();
        if (lines.isEmpty()) {
            return List.of();
        }
        Map<UUID, CostState> costs = ledger.load(lines.stream().map(PurchaseInvoiceLine::getBookingCost).distinct().toList())
                .stream()
                .collect(Collectors.toMap(s -> s.cost().getBookingCostId(), Function.identity()));
        Map<PurchaseInvoice, Set<UUID>> costsPerInvoice = new LinkedHashMap<>();
        lines.forEach(l -> costsPerInvoice.computeIfAbsent(l.getPurchaseInvoice(), k -> new LinkedHashSet<>())
                .add(l.getBookingCost().getBookingCostId()));
        List<InvoiceOpen> result = new ArrayList<>();
        costsPerInvoice.forEach((invoice, costIds) -> {
            List<InstallmentState> released = costIds.stream()
                    .map(costs::get)
                    .flatMap(s -> s.installments().stream())
                    .filter(i -> i.installment().getReleasedAt() != null && i.payable().signum() > 0)
                    .sorted(Comparator.comparing((InstallmentState i) -> i.installment().getDueDate()))
                    .toList();
            BigDecimal payable = released.stream().map(InstallmentState::payable).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (payable.signum() > 0) {
                result.add(new InvoiceOpen(invoice, payable,
                        released.stream().map(i -> i.installment().getBookingCostInstallmentId()).toList()));
            }
        });
        return result;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hulp
    // ---------------------------------------------------------------------------------------------------------------

    /** Termijnen van een leverancier met nog iets te betalen (geen tegoed, niet in een betaalrun). */
    private List<InstallmentState> payableStates(UUID organizationId, UUID supplierId) {
        List<BookingCostInstallment> installments = installmentRepository.findActiveForSupplier(organizationId, supplierId);
        Map<UUID, InstallmentState> states = states(installments);
        return installments.stream()
                .map(i -> states.get(i.getBookingCostInstallmentId()))
                .filter(s -> s.payable().signum() > 0)
                .toList();
    }

    private Map<UUID, InstallmentState> states(Collection<BookingCostInstallment> installments) {
        if (installments.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<SupplierPaymentAllocation>> allocations = allocationRepository
                .findByInstallmentIds(installments.stream().map(BookingCostInstallment::getBookingCostInstallmentId).toList())
                .stream()
                .collect(Collectors.groupingBy(a -> a.getInstallment().getBookingCostInstallmentId()));
        Map<UUID, InstallmentState> result = new HashMap<>();
        installments.forEach(i -> result.put(i.getBookingCostInstallmentId(),
                new InstallmentState(i, allocations.getOrDefault(i.getBookingCostInstallmentId(), List.of()))));
        return result;
    }

    private BankTransactionDto toDto(BankTransaction t, Supplier supplier, List<LinkSuggestionDto> suggestions) {
        SupplierPayment payment = t.getSupplierPayment();
        return new BankTransactionDto(t.getBankTransactionId(), t.getBookingDate(), t.getAmount(), t.getAccountIban(),
                t.getCounterpartyIban(), t.getCounterpartyName(), t.getDescription(), t.getEndToEndId(), t.getFileName(),
                t.getMatchType(), t.isIgnored(), t.getMatchedAt(), t.getMatchedBy(),
                payment == null ? null : payment.getSupplierPaymentId(),
                payment == null || payment.getPaymentBatch() == null ? null : payment.getPaymentBatch().getPaymentBatchId(),
                supplier == null ? null : supplier.getSupplierId(), supplier == null ? null : supplier.getName(),
                suggestions);
    }

    private BankTransaction transaction(UUID id) {
        BankTransaction transaction = transactionRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Bank transaction not found with id: " + id));
        access.verifyVisible(transaction.getTenantOrganization(), "Bank transaction", id);
        return transaction;
    }

    private BankTransaction openDebit(UUID id) {
        BankTransaction transaction = transaction(id);
        access.verifyOrganization(transaction.getTenantOrganization());
        if (!transaction.isOpen()) {
            throw new ConflictException("Deze regel is al gekoppeld of genegeerd");
        }
        if (!transaction.isDebit()) {
            throw new ConflictException("Alleen een afschrijving kan aan een betaling worden gekoppeld");
        }
        return transaction;
    }

    /** Het afschrift hoort bij één organisatie: een platformbeheerder zonder organisatie kan het niet inlezen. */
    private static UUID organization() {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new AccessDeniedException("Een bankafschrift hoort bij een organisatie");
        }
        return organizationId;
    }
}
