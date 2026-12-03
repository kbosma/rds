package nl.puurkroatie.rds.purchase.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Een termijn aanpassen voor een eenmalige afspraak (§5.2). Een ander bedrag gaat ten koste van (of ten gunste van) het
 * laatste termijn, zodat het totaal blijft kloppen; het laatste termijn zelf is altijd de rest.
 */
public record InstallmentUpdateDto(
        @NotNull LocalDate dueDate,
        @NotNull @Digits(integer = 10, fraction = 2) BigDecimal amount) {
}
