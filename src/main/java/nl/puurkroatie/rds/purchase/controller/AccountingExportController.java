package nl.puurkroatie.rds.purchase.controller;

import jakarta.validation.Valid;
import nl.puurkroatie.rds.purchase.dto.AccountingExportCreateDto;
import nl.puurkroatie.rds.purchase.dto.AccountingExportDto;
import nl.puurkroatie.rds.purchase.dto.AccountingExportPreviewDto;
import nl.puurkroatie.rds.purchase.service.AccountingExportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Export naar de boekhouding (§13.4, §15): CSV en pdf's in één zip. */
@RestController
@RequestMapping("/api/accounting-exports")
public class AccountingExportController {

    private final AccountingExportService exportService;

    public AccountingExportController(AccountingExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ACCOUNTING_EXPORT_READ')")
    public List<AccountingExportDto> findAll() {
        return exportService.findAll();
    }

    /** Wat er in een export voor de periode zou komen; zonder periode de voorgestelde. */
    @GetMapping("/preview")
    @PreAuthorize("hasAuthority('ACCOUNTING_EXPORT_READ')")
    public AccountingExportPreviewDto preview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate until) {
        return exportService.preview(from, until);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ACCOUNTING_EXPORT_CREATE')")
    public ResponseEntity<AccountingExportDto> create(@RequestBody @Valid AccountingExportCreateDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(exportService.create(dto));
    }

    @GetMapping("/{id}/file")
    @PreAuthorize("hasAuthority('ACCOUNTING_EXPORT_READ')")
    public ResponseEntity<byte[]> file(@PathVariable UUID id) {
        AccountingExportService.ExportDownload download = exportService.file(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("application/zip"));
        headers.setContentDisposition(ContentDisposition.attachment().filename(download.fileName()).build());
        return ResponseEntity.ok().headers(headers).body(download.content());
    }
}
