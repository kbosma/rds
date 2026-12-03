package nl.puurkroatie.rds.purchase.service.impl;

import jakarta.persistence.EntityNotFoundException;
import nl.puurkroatie.rds.booking.entity.Supplier;
import nl.puurkroatie.rds.booking.repository.SupplierRepository;
import nl.puurkroatie.rds.purchase.dto.SupplierPaymentRuleDto;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentRule;
import nl.puurkroatie.rds.purchase.mapper.PurchaseMapper;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentRuleRepository;
import nl.puurkroatie.rds.purchase.service.InstallmentSchedule;
import nl.puurkroatie.rds.purchase.service.PurchaseAccess;
import nl.puurkroatie.rds.purchase.service.SupplierPaymentRuleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class SupplierPaymentRuleServiceImpl implements SupplierPaymentRuleService {

    /** Een schema met meer regels is in de praktijk een vergissing. */
    private static final int MAX_RULES = 6;

    private final SupplierPaymentRuleRepository ruleRepository;
    private final SupplierRepository supplierRepository;
    private final PurchaseMapper mapper;
    private final PurchaseAccess access;

    public SupplierPaymentRuleServiceImpl(SupplierPaymentRuleRepository ruleRepository,
                                          SupplierRepository supplierRepository,
                                          PurchaseMapper mapper,
                                          PurchaseAccess access) {
        this.ruleRepository = ruleRepository;
        this.supplierRepository = supplierRepository;
        this.mapper = mapper;
        this.access = access;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupplierPaymentRuleDto> findBySupplierId(UUID supplierId) {
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new EntityNotFoundException("Supplier not found with id: " + supplierId));
        access.verifyVisible(supplier.getTenantOrganization(), "Supplier", supplierId);
        return ruleRepository.findBySupplierSupplierIdOrderBySequence(supplierId).stream()
                .map(mapper::toDto)
                .toList();
    }

    @Override
    public List<SupplierPaymentRuleDto> replace(UUID supplierId, List<SupplierPaymentRuleDto> rules) {
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new EntityNotFoundException("Supplier not found with id: " + supplierId));
        access.verifyOrganization(supplier.getTenantOrganization());
        List<SupplierPaymentRuleDto> wanted = rules == null ? List.of() : rules;
        if (wanted.size() > MAX_RULES) {
            throw new IllegalArgumentException("Een betaalschema heeft hooguit " + MAX_RULES + " regels");
        }
        InstallmentSchedule.validate(wanted.stream()
                .map(r -> new InstallmentSchedule.Rule(r.percentage(), r.anchor(), r.offsetDays()))
                .toList());

        ruleRepository.deleteBySupplierId(supplierId);
        Supplier managed = supplierRepository.getReferenceById(supplierId);
        for (int i = 0; i < wanted.size(); i++) {
            SupplierPaymentRuleDto r = wanted.get(i);
            ruleRepository.save(new SupplierPaymentRule(managed, i + 1, r.percentage(), r.anchor(), r.offsetDays()));
        }
        return findBySupplierId(supplierId);
    }
}
