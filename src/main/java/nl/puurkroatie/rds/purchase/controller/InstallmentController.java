package nl.puurkroatie.rds.purchase.controller;

import jakarta.validation.Valid;
import nl.puurkroatie.rds.purchase.dto.BookingCostDto;
import nl.puurkroatie.rds.purchase.dto.InstallmentUpdateDto;
import nl.puurkroatie.rds.purchase.dto.PaymentRegistrationDto;
import nl.puurkroatie.rds.purchase.service.InstallmentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Termijnen van een inkooppost. Elke handeling geeft de hele inkooppost terug. */
@RestController
@RequestMapping("/api/booking-cost-installments")
public class InstallmentController {

    private final InstallmentService installmentService;

    public InstallmentController(InstallmentService installmentService) {
        this.installmentService = installmentService;
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PURCHASE_UPDATE')")
    public BookingCostDto update(@PathVariable UUID id, @RequestBody @Valid InstallmentUpdateDto dto) {
        return installmentService.update(id, dto);
    }

    @PutMapping("/{id}/release")
    @PreAuthorize("hasAuthority('PURCHASE_UPDATE')")
    public BookingCostDto release(@PathVariable UUID id) {
        return installmentService.release(id);
    }

    /** Handmatig (deels) op betaald zetten, met datum en betaalwijze (fase 1). */
    @PostMapping("/{id}/payments")
    @PreAuthorize("hasAuthority('PURCHASE_UPDATE')")
    public ResponseEntity<BookingCostDto> registerPayment(@PathVariable UUID id,
                                                          @RequestBody @Valid PaymentRegistrationDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(installmentService.registerPayment(id, dto));
    }
}
