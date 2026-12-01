package nl.puurkroatie.rds.bookerportal.controller;

import jakarta.validation.Valid;
import nl.puurkroatie.rds.bookerportal.dto.PortalDietaryDto;
import nl.puurkroatie.rds.bookerportal.dto.PortalDietaryUpdateDto;
import nl.puurkroatie.rds.bookerportal.security.BookerContext;
import nl.puurkroatie.rds.bookerportal.service.BookerPortalDietaryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Reizigers van de eigen boeking en hun dieetwensen (de boeking komt uit het token). */
@RestController
@RequestMapping("/api/booker-portal/travelers")
public class BookerPortalTravelerController {

    private final BookerPortalDietaryService dietaryService;

    public BookerPortalTravelerController(BookerPortalDietaryService dietaryService) {
        this.dietaryService = dietaryService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('BOOKER_PORTAL_READ')")
    public ResponseEntity<PortalDietaryDto> findAll() {
        return ResponseEntity.ok(dietaryService.find(BookerContext.getBookingId()));
    }

    @PutMapping("/{id}/dietary")
    @PreAuthorize("hasAuthority('BOOKER_PORTAL_UPDATE')")
    public ResponseEntity<PortalDietaryDto> updateDietary(@PathVariable UUID id, @Valid @RequestBody PortalDietaryUpdateDto dto) {
        return ResponseEntity.ok(dietaryService.update(BookerContext.getBookingId(), id, dto));
    }
}
