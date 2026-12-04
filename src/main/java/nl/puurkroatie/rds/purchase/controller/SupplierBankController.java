package nl.puurkroatie.rds.purchase.controller;

import jakarta.validation.Valid;
import nl.puurkroatie.rds.purchase.dto.SupplierBankChangeDto;
import nl.puurkroatie.rds.purchase.dto.SupplierBankChangeRequestDto;
import nl.puurkroatie.rds.purchase.dto.SupplierBankDto;
import nl.puurkroatie.rds.purchase.service.SupplierBankService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Bankgegevens van leveranciers en IBAN-wijzigingen met goedkeuring (§11.3). */
@RestController
public class SupplierBankController {

    private final SupplierBankService bankService;

    public SupplierBankController(SupplierBankService bankService) {
        this.bankService = bankService;
    }

    @GetMapping("/api/suppliers/{id}/bank")
    @PreAuthorize("hasAuthority('SUPPLIER_READ')")
    public SupplierBankDto findBySupplier(@PathVariable UUID id) {
        return bankService.findBySupplier(id);
    }

    /** Een nieuw IBAN vastleggen; het geldt pas na goedkeuring. */
    @PutMapping("/api/suppliers/{id}/bank")
    @PreAuthorize("hasAuthority('SUPPLIER_BANK_UPDATE')")
    public SupplierBankDto requestChange(@PathVariable UUID id, @RequestBody @Valid SupplierBankChangeRequestDto dto) {
        return bankService.requestChange(id, dto);
    }

    @GetMapping("/api/supplier-bank-changes")
    @PreAuthorize("hasAuthority('SUPPLIER_BANK_UPDATE')")
    public List<SupplierBankChangeDto> pending() {
        return bankService.pending();
    }

    @PutMapping("/api/supplier-bank-changes/{id}/approve")
    @PreAuthorize("hasAuthority('SUPPLIER_BANK_UPDATE')")
    public SupplierBankDto approve(@PathVariable UUID id) {
        return bankService.approve(id);
    }

    @PutMapping("/api/supplier-bank-changes/{id}/reject")
    @PreAuthorize("hasAuthority('SUPPLIER_BANK_UPDATE')")
    public SupplierBankDto reject(@PathVariable UUID id) {
        return bankService.reject(id);
    }
}
