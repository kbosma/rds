package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.BookingCostDto;
import nl.puurkroatie.rds.purchase.dto.InstallmentUpdateDto;
import nl.puurkroatie.rds.purchase.dto.PaymentRegistrationDto;

import java.util.UUID;

/** Termijnen van een inkooppost (§5.3, §5.4). Elke handeling geeft de hele inkooppost terug. */
public interface InstallmentService {

    /** Vervaldatum en bedrag aanpassen voor een eenmalige afspraak; het verschil gaat naar het laatste termijn. */
    BookingCostDto update(UUID installmentId, InstallmentUpdateDto dto);

    /** Handmatig vrijgeven om te betalen (besluit 10: met {@code PURCHASE_UPDATE}). */
    BookingCostDto release(UUID installmentId);

    /** Handmatig (deels) op betaald zetten met datum en betaalwijze (fase 1). */
    BookingCostDto registerPayment(UUID installmentId, PaymentRegistrationDto dto);
}
