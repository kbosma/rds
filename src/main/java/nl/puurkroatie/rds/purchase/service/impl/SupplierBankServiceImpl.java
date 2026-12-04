package nl.puurkroatie.rds.purchase.service.impl;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.auth.entity.Organization;
import nl.puurkroatie.rds.auth.repository.AccountRepository;
import nl.puurkroatie.rds.auth.repository.OrganizationRepository;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.entity.Supplier;
import nl.puurkroatie.rds.booking.repository.SupplierRepository;
import nl.puurkroatie.rds.common.ConflictException;
import nl.puurkroatie.rds.email.service.EmailMessage;
import nl.puurkroatie.rds.email.service.EmailSender;
import nl.puurkroatie.rds.purchase.dto.SupplierBankChangeDto;
import nl.puurkroatie.rds.purchase.dto.SupplierBankChangeRequestDto;
import nl.puurkroatie.rds.purchase.dto.SupplierBankDto;
import nl.puurkroatie.rds.purchase.entity.BankChangeStatus;
import nl.puurkroatie.rds.purchase.entity.SupplierBankChange;
import nl.puurkroatie.rds.purchase.repository.SupplierBankChangeRepository;
import nl.puurkroatie.rds.purchase.sepa.Iban;
import nl.puurkroatie.rds.purchase.service.FourEyes;
import nl.puurkroatie.rds.purchase.service.PurchaseAccess;
import nl.puurkroatie.rds.purchase.service.SupplierBankService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional
public class SupplierBankServiceImpl implements SupplierBankService {

    static final String BANK_AUTHORITY = "SUPPLIER_BANK_UPDATE";
    /** Wachttijd bij één goedkeurder (§11.2). */
    static final Duration SINGLE_PERSON_WAIT = Duration.ofHours(24);
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");
    private static final Logger log = LoggerFactory.getLogger(SupplierBankServiceImpl.class);

    private final SupplierRepository supplierRepository;
    private final SupplierBankChangeRepository changeRepository;
    private final OrganizationRepository organizationRepository;
    private final AccountRepository accountRepository;
    private final EmailSender emailSender;
    private final PurchaseAccess access;
    private final FourEyes fourEyes;
    private final Clock clock;

    public SupplierBankServiceImpl(SupplierRepository supplierRepository,
                                   SupplierBankChangeRepository changeRepository,
                                   OrganizationRepository organizationRepository,
                                   AccountRepository accountRepository,
                                   EmailSender emailSender,
                                   PurchaseAccess access,
                                   FourEyes fourEyes,
                                   Clock clock) {
        this.supplierRepository = supplierRepository;
        this.changeRepository = changeRepository;
        this.organizationRepository = organizationRepository;
        this.accountRepository = accountRepository;
        this.emailSender = emailSender;
        this.access = access;
        this.fourEyes = fourEyes;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public SupplierBankDto findBySupplier(UUID supplierId) {
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new EntityNotFoundException("Supplier not found with id: " + supplierId));
        access.verifyVisible(supplier.getTenantOrganization(), "Supplier", supplierId);
        return toDto(supplier);
    }

    @Override
    public SupplierBankDto requestChange(UUID supplierId, SupplierBankChangeRequestDto dto) {
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new EntityNotFoundException("Supplier not found with id: " + supplierId));
        access.verifyOrganization(supplier.getTenantOrganization());
        if (!dto.phoneVerified()) {
            throw new IllegalArgumentException("Controleer het nieuwe IBAN eerst telefonisch bij de leverancier, op het"
                    + " telefoonnummer dat al bekend was");
        }
        String iban = Iban.require(dto.iban());
        String bic = Iban.optionalBic(dto.bic());
        String holder = dto.accountHolderName().strip();
        if (changeRepository.existsBySupplierSupplierIdAndStatus(supplierId, BankChangeStatus.PENDING)) {
            throw new ConflictException("Er wacht al een IBAN-wijziging op goedkeuring voor deze leverancier");
        }
        if (iban.equals(supplier.getIban()) && holder.equals(supplier.getAccountHolderName())
                && Objects.equals(bic, supplier.getBic())) {
            throw new IllegalArgumentException("Dit zijn al de bankgegevens van deze leverancier");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        SupplierBankChange change = changeRepository.save(new SupplierBankChange(supplier, iban, bic, holder,
                TenantContext.getAccountId(), now));
        if (!fourEyes.multipleApprovers(BANK_AUTHORITY)) {
            approveAlone(change, now);
        }
        return toDto(supplierRepository.findById(supplierId).orElseThrow());
    }

    @Override
    public SupplierBankDto approve(UUID changeId) {
        SupplierBankChange change = pendingChange(changeId);
        LocalDateTime now = LocalDateTime.now(clock);
        if (Objects.equals(change.getPhoneVerifiedBy(), TenantContext.getAccountId())) {
            if (fourEyes.multipleApprovers(BANK_AUTHORITY)) {
                fourEyes.requireOtherPerson(change.getPhoneVerifiedBy(), "een IBAN-wijziging");
            }
            approveAlone(change, now);
        } else {
            apply(change.approved(TenantContext.getAccountId(), now, now));
        }
        return toDto(reloaded(change));
    }

    @Override
    public SupplierBankDto reject(UUID changeId) {
        SupplierBankChange change = pendingChange(changeId);
        changeRepository.save(change.rejected(TenantContext.getAccountId(), LocalDateTime.now(clock)));
        return toDto(reloaded(change));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupplierBankChangeDto> pending() {
        return changeRepository.findByOrganizationAndStatus(TenantContext.getOrganizationId(), BankChangeStatus.PENDING)
                .stream().map(SupplierBankServiceImpl::toDto).toList();
    }

    /** Eén goedkeurder: zelf goedkeuren, het IBAN geldt pas na 24 uur, en er gaat een mail uit (§11.2). */
    private void approveAlone(SupplierBankChange change, LocalDateTime now) {
        SupplierBankChange approved = apply(change.approved(TenantContext.getAccountId(), now,
                now.plus(SINGLE_PERSON_WAIT)));
        notifyOrganization(approved);
    }

    private SupplierBankChange apply(SupplierBankChange approved) {
        SupplierBankChange saved = changeRepository.save(approved);
        Supplier supplier = saved.getSupplier();
        supplierRepository.save(supplier.withBank(saved.getNewIban(), saved.getNewBic(), saved.getNewAccountHolder(),
                saved.getEffectiveFrom()));
        return saved;
    }

    /**
     * Mail over de wijziging naar het e-mailadres van de organisatie: zo valt een indringer die een account heeft
     * overgenomen eerder op. Gebruikers hebben (nog) geen eigen e-mailadres in RDS. Lukt het versturen niet, dan gaat
     * de wijziging gewoon door; de wachttijd blijft.
     */
    private void notifyOrganization(SupplierBankChange change) {
        try {
            Organization organization = organizationRepository.findById(change.getTenantOrganization()).orElse(null);
            if (organization == null || organization.getEmailFrom() == null || organization.getEmailFrom().isBlank()) {
                log.warn("IBAN-wijziging {} zonder mail: organisatie heeft geen e-mailadres", change.getSupplierBankChangeId());
                return;
            }
            String who = accountRepository.findById(change.getPhoneVerifiedBy()).map(a -> a.getUserName()).orElse("?");
            String body = "<p>Het IBAN van leverancier <strong>" + HtmlUtils.htmlEscape(change.getSupplier().getName())
                    + "</strong> is gewijzigd in Reisdossier.</p><ul>"
                    + "<li>Oud: " + HtmlUtils.htmlEscape(Objects.toString(change.getOldIban(), "(geen)")) + "</li>"
                    + "<li>Nieuw: " + HtmlUtils.htmlEscape(change.getNewIban()) + " t.n.v. "
                    + HtmlUtils.htmlEscape(change.getNewAccountHolder()) + "</li>"
                    + "<li>Door: " + HtmlUtils.htmlEscape(who) + "</li>"
                    + "<li>Geldt vanaf: " + change.getEffectiveFrom().format(WHEN) + "</li></ul>"
                    + "<p>Was u dit niet? Keur de wijziging dan niet goed en neem direct contact op met uw beheerder."
                    + " Tot het genoemde tijdstip wordt dit IBAN niet gebruikt in een betaalrun.</p>";
            emailSender.send(new EmailMessage(organization.getEmailFrom(), organization.getEmailFrom(),
                    "IBAN gewijzigd voor leverancier " + change.getSupplier().getName(), body));
        } catch (RuntimeException e) {
            log.warn("Mail over IBAN-wijziging {} kon niet worden verstuurd", change.getSupplierBankChangeId(), e);
        }
    }

    private Supplier reloaded(SupplierBankChange change) {
        return supplierRepository.findById(change.getSupplier().getSupplierId()).orElseThrow();
    }

    private SupplierBankChange pendingChange(UUID changeId) {
        SupplierBankChange change = changeRepository.findById(changeId)
                .orElseThrow(() -> new EntityNotFoundException("Bank change not found with id: " + changeId));
        access.verifyOrganization(change.getTenantOrganization());
        if (change.getStatus() != BankChangeStatus.PENDING) {
            throw new ConflictException("Deze IBAN-wijziging is al goedgekeurd of afgewezen");
        }
        return change;
    }

    private SupplierBankDto toDto(Supplier supplier) {
        List<SupplierBankChange> changes = changeRepository.findBySupplierSupplierIdOrderByCreatedAtDesc(supplier.getSupplierId());
        SupplierBankChangeDto pending = changes.stream()
                .filter(c -> c.getStatus() == BankChangeStatus.PENDING)
                .findFirst().map(SupplierBankServiceImpl::toDto).orElse(null);
        LocalDateTime from = supplier.getBankEffectiveFrom();
        return new SupplierBankDto(supplier.getSupplierId(), supplier.getIban(), supplier.getBic(),
                supplier.getAccountHolderName(), from, from != null && from.isAfter(LocalDateTime.now(clock)),
                supplier.isNonEuro(), pending, changes.stream().map(SupplierBankServiceImpl::toDto).toList(),
                fourEyes.multipleApprovers(BANK_AUTHORITY));
    }

    private static SupplierBankChangeDto toDto(SupplierBankChange c) {
        return new SupplierBankChangeDto(c.getSupplierBankChangeId(), c.getSupplier().getSupplierId(),
                c.getSupplier().getName(), c.getOldIban(), c.getNewIban(), c.getOldBic(), c.getNewBic(),
                c.getOldAccountHolder(), c.getNewAccountHolder(), c.getPhoneVerifiedBy(), c.getPhoneVerifiedAt(),
                c.getStatus(), c.getApprovedBy(), c.getApprovedAt(), c.getEffectiveFrom());
    }
}
