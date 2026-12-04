package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.PaymentBatchCreateDto;
import nl.puurkroatie.rds.purchase.dto.PaymentBatchDto;
import nl.puurkroatie.rds.purchase.dto.PaymentBatchListItemDto;
import nl.puurkroatie.rds.purchase.dto.PaymentMarkDto;

import java.util.List;
import java.util.UUID;

/**
 * De betaalrun (§7): verzamelen, controleren, goedkeuren (vier ogen), betaalbestand maken, en tot het afletteren in
 * fase 3 de overboekingen handmatig op betaald of mislukt zetten. Alleen als de organisatie betaalt via RDS (§13.2).
 */
public interface PaymentBatchService {

    List<PaymentBatchListItemDto> findAll();

    PaymentBatchDto findById(UUID id);

    PaymentBatchDto create(PaymentBatchCreateDto dto);

    /** Eén termijn uit een overboeking halen (alleen bij een concept). */
    PaymentBatchDto removeInstallment(UUID batchId, UUID paymentId, UUID installmentId);

    /** Een hele overboeking uit de run halen (alleen bij een concept). */
    PaymentBatchDto removePayment(UUID batchId, UUID paymentId);

    PaymentBatchDto approve(UUID id);

    /** Het betaalbestand; de eerste keer wordt het gemaakt en gaan de overboekingen op verstuurd. */
    Pain001File pain001(UUID id);

    PaymentBatchDto cancel(UUID id);

    PaymentBatchDto markPaid(UUID batchId, UUID paymentId, PaymentMarkDto dto);

    PaymentBatchDto markFailed(UUID batchId, UUID paymentId, PaymentMarkDto dto);

    /** Alle verstuurde overboekingen op betaald. */
    PaymentBatchDto markAllPaid(UUID batchId, PaymentMarkDto dto);

    record Pain001File(byte[] content, String fileName) {
    }
}
