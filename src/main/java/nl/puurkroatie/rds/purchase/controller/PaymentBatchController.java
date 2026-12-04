package nl.puurkroatie.rds.purchase.controller;

import jakarta.validation.Valid;
import nl.puurkroatie.rds.purchase.dto.PaymentBatchCreateDto;
import nl.puurkroatie.rds.purchase.dto.PaymentBatchDto;
import nl.puurkroatie.rds.purchase.dto.PaymentBatchListItemDto;
import nl.puurkroatie.rds.purchase.dto.PaymentMarkDto;
import nl.puurkroatie.rds.purchase.service.PaymentBatchService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Betaalruns (§7, §15). */
@RestController
@RequestMapping("/api/payment-batches")
public class PaymentBatchController {

    private final PaymentBatchService batchService;

    public PaymentBatchController(PaymentBatchService batchService) {
        this.batchService = batchService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_READ')")
    public List<PaymentBatchListItemDto> findAll() {
        return batchService.findAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_READ')")
    public PaymentBatchDto findById(@PathVariable UUID id) {
        return batchService.findById(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public ResponseEntity<PaymentBatchDto> create(@RequestBody @Valid PaymentBatchCreateDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(batchService.create(dto));
    }

    @DeleteMapping("/{id}/payments/{paymentId}")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public PaymentBatchDto removePayment(@PathVariable UUID id, @PathVariable UUID paymentId) {
        return batchService.removePayment(id, paymentId);
    }

    @DeleteMapping("/{id}/payments/{paymentId}/installments/{installmentId}")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public PaymentBatchDto removeInstallment(@PathVariable UUID id, @PathVariable UUID paymentId,
                                             @PathVariable UUID installmentId) {
        return batchService.removeInstallment(id, paymentId, installmentId);
    }

    @PutMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_APPROVE')")
    public PaymentBatchDto approve(@PathVariable UUID id) {
        return batchService.approve(id);
    }

    /** Het betaalbestand (pain.001.001.09). De eerste keer wordt het gemaakt en gaan de overboekingen op verstuurd. */
    @GetMapping("/{id}/pain001")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public ResponseEntity<byte[]> pain001(@PathVariable UUID id) {
        PaymentBatchService.Pain001File file = batchService.pain001(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_XML);
        headers.setContentDisposition(ContentDisposition.attachment().filename(file.fileName()).build());
        return ResponseEntity.ok().headers(headers).body(file.content());
    }

    @PutMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public PaymentBatchDto cancel(@PathVariable UUID id) {
        return batchService.cancel(id);
    }

    @PutMapping("/{id}/paid")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public PaymentBatchDto markAllPaid(@PathVariable UUID id, @RequestBody(required = false) @Valid PaymentMarkDto dto) {
        return batchService.markAllPaid(id, dto);
    }

    @PutMapping("/{id}/payments/{paymentId}/paid")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public PaymentBatchDto markPaid(@PathVariable UUID id, @PathVariable UUID paymentId,
                                    @RequestBody(required = false) @Valid PaymentMarkDto dto) {
        return batchService.markPaid(id, paymentId, dto);
    }

    @PutMapping("/{id}/payments/{paymentId}/failed")
    @PreAuthorize("hasAuthority('SUPPLIER_PAYMENT_CREATE')")
    public PaymentBatchDto markFailed(@PathVariable UUID id, @PathVariable UUID paymentId,
                                      @RequestBody(required = false) @Valid PaymentMarkDto dto) {
        return batchService.markFailed(id, paymentId, dto);
    }
}
