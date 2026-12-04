package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Kop en regels van een inkoopfactuur, bij invoeren en wijzigen (§6.2). Het bestand gaat apart. */
public record PurchaseInvoiceSaveDto(
        @NotNull UUID supplierId,
        @NotBlank @Size(max = 50) String invoiceNumber,
        @NotNull LocalDate invoiceDate,
        LocalDate dueDate,
        @NotNull BigDecimal totalAmount,
        @NotNull @Size(max = 500) List<@Valid @NotNull PurchaseInvoiceLineSaveDto> lines) {
}
