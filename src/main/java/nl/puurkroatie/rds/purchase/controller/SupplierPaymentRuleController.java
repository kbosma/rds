package nl.puurkroatie.rds.purchase.controller;

import jakarta.validation.Valid;
import nl.puurkroatie.rds.purchase.dto.SupplierPaymentScheduleDto;
import nl.puurkroatie.rds.purchase.service.SupplierPaymentRuleService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Het betaalschema bij de leverancier (§5.1). Hoort bij de leverancier, dus de leveranciersrechten. */
@RestController
@RequestMapping("/api/suppliers/{supplierId}/payment-rules")
public class SupplierPaymentRuleController {

    private final SupplierPaymentRuleService ruleService;

    public SupplierPaymentRuleController(SupplierPaymentRuleService ruleService) {
        this.ruleService = ruleService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('SUPPLIER_READ')")
    public SupplierPaymentScheduleDto find(@PathVariable UUID supplierId) {
        return new SupplierPaymentScheduleDto(ruleService.findBySupplierId(supplierId));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('SUPPLIER_UPDATE')")
    public SupplierPaymentScheduleDto replace(@PathVariable UUID supplierId,
                                              @RequestBody @Valid SupplierPaymentScheduleDto dto) {
        return new SupplierPaymentScheduleDto(ruleService.replace(supplierId, dto.rules()));
    }
}
