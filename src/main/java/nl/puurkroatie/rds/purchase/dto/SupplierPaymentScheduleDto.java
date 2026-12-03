package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Het betaalschema van een leverancier: de regels in volgorde. Leeg = de vaste regel (100%, 30 dagen na factuurdatum). */
public record SupplierPaymentScheduleDto(@NotNull List<@Valid @NotNull SupplierPaymentRuleDto> rules) {
}
