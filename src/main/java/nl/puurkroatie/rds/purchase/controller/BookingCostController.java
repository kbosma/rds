package nl.puurkroatie.rds.purchase.controller;

import jakarta.validation.Valid;
import nl.puurkroatie.rds.purchase.dto.BookingCostCreateDto;
import nl.puurkroatie.rds.purchase.dto.BookingCostDto;
import nl.puurkroatie.rds.purchase.dto.BookingCostUpdateDto;
import nl.puurkroatie.rds.purchase.dto.CoverageCheckDto;
import nl.puurkroatie.rds.purchase.service.BookingCostService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Inkoopposten (docs/voorstel-leveranciersbetalingen.md, §15). Nooit bereikbaar vanuit het boekerportaal. */
@RestController
@RequestMapping("/api/booking-costs")
public class BookingCostController {

    private final BookingCostService bookingCostService;

    public BookingCostController(BookingCostService bookingCostService) {
        this.bookingCostService = bookingCostService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PURCHASE_READ')")
    public List<BookingCostDto> findByBookingId(@RequestParam UUID bookingId) {
        return bookingCostService.findByBookingId(bookingId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PURCHASE_READ')")
    public BookingCostDto findById(@PathVariable UUID id) {
        return bookingCostService.findById(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PURCHASE_CREATE')")
    public ResponseEntity<BookingCostDto> create(@RequestBody @Valid BookingCostCreateDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingCostService.create(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PURCHASE_UPDATE')")
    public BookingCostDto update(@PathVariable UUID id, @RequestBody @Valid BookingCostUpdateDto dto) {
        return bookingCostService.update(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PURCHASE_DELETE')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        bookingCostService.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** De dekking als je deze post nu bevestigt (§12.4); de medewerkersapp toont zo nodig eerst een waarschuwing. */
    @GetMapping("/{id}/coverage-check")
    @PreAuthorize("hasAuthority('PURCHASE_READ')")
    public CoverageCheckDto coverageCheck(@PathVariable UUID id) {
        return bookingCostService.coverageCheck(id);
    }

    /** Bevestigen: maakt de termijnen. 409 bij te weinig dekking, tenzij {@code acknowledgeCoverage=true}. */
    @PutMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('PURCHASE_UPDATE')")
    public BookingCostDto confirm(@PathVariable UUID id,
                                  @RequestParam(defaultValue = "false") boolean acknowledgeCoverage) {
        return bookingCostService.confirm(id, acknowledgeCoverage);
    }
}
