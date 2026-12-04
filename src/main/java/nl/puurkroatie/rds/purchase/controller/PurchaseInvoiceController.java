package nl.puurkroatie.rds.purchase.controller;

import jakarta.validation.Valid;
import nl.puurkroatie.rds.purchase.dto.InvoiceRejectDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseInvoiceDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseInvoiceListItemDto;
import nl.puurkroatie.rds.purchase.dto.PurchaseInvoiceSaveDto;
import nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceStatus;
import nl.puurkroatie.rds.purchase.service.PurchaseInvoiceService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/** Inkoopfacturen en verzamelfacturen (§6, §15). */
@RestController
@RequestMapping("/api/purchase-invoices")
public class PurchaseInvoiceController {

    private final PurchaseInvoiceService invoiceService;

    public PurchaseInvoiceController(PurchaseInvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PURCHASE_INVOICE_READ')")
    public List<PurchaseInvoiceListItemDto> findAll(@RequestParam(required = false) String status) {
        return invoiceService.findAll(status == null || status.isBlank() ? null : PurchaseInvoiceStatus.fromValue(status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PURCHASE_INVOICE_READ')")
    public PurchaseInvoiceDto findById(@PathVariable UUID id) {
        return invoiceService.findById(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PURCHASE_INVOICE_CREATE')")
    public ResponseEntity<PurchaseInvoiceDto> create(@RequestBody @Valid PurchaseInvoiceSaveDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(invoiceService.create(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PURCHASE_INVOICE_UPDATE')")
    public PurchaseInvoiceDto update(@PathVariable UUID id, @RequestBody @Valid PurchaseInvoiceSaveDto dto) {
        return invoiceService.update(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PURCHASE_INVOICE_UPDATE')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        invoiceService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping(value = "/{id}/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('PURCHASE_INVOICE_UPDATE')")
    public PurchaseInvoiceDto attachFile(@PathVariable UUID id, @RequestParam("file") MultipartFile file) throws IOException {
        return invoiceService.attachFile(id, new PurchaseInvoiceService.InvoiceFile(file.getBytes(),
                file.getOriginalFilename(), file.getContentType()));
    }

    @GetMapping("/{id}/file")
    @PreAuthorize("hasAuthority('PURCHASE_INVOICE_READ')")
    public ResponseEntity<byte[]> file(@PathVariable UUID id) {
        PurchaseInvoiceService.InvoiceFile file = invoiceService.file(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(file.contentType()));
        headers.setContentDisposition(ContentDisposition.inline().filename(file.fileName(), StandardCharsets.UTF_8).build());
        return ResponseEntity.ok().headers(headers).body(file.content());
    }

    @PutMapping("/{id}/ready")
    @PreAuthorize("hasAuthority('PURCHASE_INVOICE_UPDATE')")
    public PurchaseInvoiceDto submit(@PathVariable UUID id) {
        return invoiceService.submit(id);
    }

    @PutMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('PURCHASE_INVOICE_APPROVE')")
    public PurchaseInvoiceDto approve(@PathVariable UUID id) {
        return invoiceService.approve(id);
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('PURCHASE_INVOICE_APPROVE')")
    public PurchaseInvoiceDto reject(@PathVariable UUID id, @RequestBody(required = false) @Valid InvoiceRejectDto dto) {
        return invoiceService.reject(id, dto == null ? null : dto.reason());
    }
}
