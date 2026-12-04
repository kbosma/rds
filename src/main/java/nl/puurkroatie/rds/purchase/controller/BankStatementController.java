package nl.puurkroatie.rds.purchase.controller;

import nl.puurkroatie.rds.purchase.dto.BankStatementResultDto;
import nl.puurkroatie.rds.purchase.dto.BankTransactionDto;
import nl.puurkroatie.rds.purchase.dto.BankTransactionLinkDto;
import nl.puurkroatie.rds.purchase.dto.LinkableInstallmentDto;
import nl.puurkroatie.rds.purchase.service.BankStatementService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Afletteren met het bankafschrift (§9, §15): camt.053 uploaden en de regels die nog gekoppeld moeten worden. */
@RestController
public class BankStatementController {

    private final BankStatementService bankStatementService;

    public BankStatementController(BankStatementService bankStatementService) {
        this.bankStatementService = bankStatementService;
    }

    @PostMapping(value = "/api/bank-statements", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public ResponseEntity<BankStatementResultDto> upload(@RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bankStatementService.upload(file.getOriginalFilename(), file.getBytes()));
    }

    /** {@code status=open} (standaard): nog te koppelen; {@code status=handled}: gekoppeld of genegeerd. */
    @GetMapping("/api/bank-transactions")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_READ')")
    public List<BankTransactionDto> findAll(@RequestParam(defaultValue = "open") String status,
                                            @RequestParam(defaultValue = "false") boolean includeIgnored) {
        return switch (status) {
            case "open" -> bankStatementService.open(includeIgnored);
            case "handled" -> bankStatementService.handled();
            default -> throw new IllegalArgumentException("Onbekende status: " + status);
        };
    }

    @GetMapping("/api/bank-transactions/count")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_READ')")
    public Map<String, Long> countOpen() {
        return Map.of("open", bankStatementService.countOpen());
    }

    @GetMapping("/api/bank-transactions/{id}/linkable")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public List<LinkableInstallmentDto> linkable(@PathVariable UUID id, @RequestParam UUID supplierId) {
        return bankStatementService.linkable(id, supplierId);
    }

    @PutMapping("/api/bank-transactions/{id}/link")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public BankTransactionDto link(@PathVariable UUID id, @RequestBody BankTransactionLinkDto dto) {
        return bankStatementService.link(id, dto);
    }

    @PutMapping("/api/bank-transactions/{id}/unlink")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public BankTransactionDto unlink(@PathVariable UUID id) {
        return bankStatementService.unlink(id);
    }

    @PutMapping("/api/bank-transactions/{id}/ignore")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public BankTransactionDto ignore(@PathVariable UUID id) {
        return bankStatementService.ignore(id, true);
    }

    @PutMapping("/api/bank-transactions/{id}/unignore")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public BankTransactionDto unignore(@PathVariable UUID id) {
        return bankStatementService.ignore(id, false);
    }
}
