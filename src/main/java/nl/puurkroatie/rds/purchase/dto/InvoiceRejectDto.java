package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.Size;

/** Afkeuren, met een reden voor de leverancier of een collega. */
public record InvoiceRejectDto(@Size(max = 255) String reason) {
}
