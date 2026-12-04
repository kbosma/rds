package nl.puurkroatie.rds.purchase.controller;

import jakarta.validation.Valid;
import nl.puurkroatie.rds.purchase.dto.OrganizationBankAccountDto;
import nl.puurkroatie.rds.purchase.service.OrganizationBankAccountService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** De betaalrekening(en) van de eigen organisatie (§7.5); beheer onder de organisatie-instellingen. */
@RestController
@RequestMapping("/api/organization-bank-accounts")
public class OrganizationBankAccountController {

    private final OrganizationBankAccountService service;

    public OrganizationBankAccountController(OrganizationBankAccountService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ORGANIZATION_SETTINGS_READ', 'SUPPLIER_PAYMENT_READ')")
    public List<OrganizationBankAccountDto> findMine() {
        return service.findMine();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ORGANIZATION_SETTINGS_UPDATE')")
    public ResponseEntity<OrganizationBankAccountDto> create(@RequestBody @Valid OrganizationBankAccountDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ORGANIZATION_SETTINGS_UPDATE')")
    public OrganizationBankAccountDto update(@PathVariable UUID id, @RequestBody @Valid OrganizationBankAccountDto dto) {
        return service.update(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ORGANIZATION_SETTINGS_UPDATE')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
