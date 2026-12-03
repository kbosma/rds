package nl.puurkroatie.rds.purchase.controller;

import nl.puurkroatie.rds.purchase.dto.BookingCostDto;
import nl.puurkroatie.rds.purchase.service.SupplierPaymentService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Betalingen aan leveranciers: het bewijs, en een handmatig vastgelegde betaling ongedaan maken. */
@RestController
@RequestMapping("/api/supplier-payments")
public class SupplierPaymentController {

    private final SupplierPaymentService supplierPaymentService;

    public SupplierPaymentController(SupplierPaymentService supplierPaymentService) {
        this.supplierPaymentService = supplierPaymentService;
    }

    @PutMapping(value = "/{id}/receipt", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('PURCHASE_UPDATE')")
    public BookingCostDto attachReceipt(@PathVariable UUID id, @RequestParam("file") MultipartFile file) throws IOException {
        return supplierPaymentService.attachReceipt(id, new SupplierPaymentService.Receipt(file.getBytes(),
                file.getOriginalFilename(), file.getContentType()));
    }

    @GetMapping("/{id}/receipt")
    @PreAuthorize("hasAuthority('PURCHASE_READ')")
    public ResponseEntity<byte[]> receipt(@PathVariable UUID id) {
        SupplierPaymentService.Receipt receipt = supplierPaymentService.receipt(id);
        MediaType mediaType = MediaType.parseMediaType(receipt.contentType());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        headers.setContentDisposition(ContentDisposition.inline().filename(receipt.fileName(), StandardCharsets.UTF_8).build());
        return ResponseEntity.ok().headers(headers).body(receipt.content());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PURCHASE_DELETE')")
    public BookingCostDto delete(@PathVariable UUID id) {
        return supplierPaymentService.delete(id);
    }
}
