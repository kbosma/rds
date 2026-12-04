package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** Een export maken voor een periode (§13.4). */
public record AccountingExportCreateDto(@NotNull LocalDate periodFrom, @NotNull LocalDate periodUntil) {
}
