package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.entity.PaymentBatch;
import nl.puurkroatie.rds.purchase.entity.PaymentBatchStatus;
import nl.puurkroatie.rds.purchase.entity.SupplierPaymentStatus;
import nl.puurkroatie.rds.purchase.repository.PaymentBatchRepository;
import nl.puurkroatie.rds.purchase.repository.SupplierPaymentRepository;
import org.springframework.stereotype.Component;

/**
 * Houdt de status van een betaalrun bij als zijn overboekingen betaald of mislukt raken (§7.4): handmatig in de
 * betaalrun, of door het afschrift (§9).
 */
@Component
public class BatchCompletion {

    private final PaymentBatchRepository batchRepository;
    private final SupplierPaymentRepository paymentRepository;

    public BatchCompletion(PaymentBatchRepository batchRepository, SupplierPaymentRepository paymentRepository) {
        this.batchRepository = batchRepository;
        this.paymentRepository = paymentRepository;
    }

    /**
     * Afgerond als alle overboekingen betaald of mislukt zijn; weer "bestand gemaakt" als er (na ontkoppelen) toch nog
     * een overboeking verstuurd is. Een geannuleerde run blijft geannuleerd.
     */
    public PaymentBatch update(PaymentBatch batch) {
        if (batch.getStatus() != PaymentBatchStatus.FILE_CREATED && batch.getStatus() != PaymentBatchStatus.COMPLETED) {
            return batch;
        }
        paymentRepository.flush();
        boolean done = paymentRepository.findByBatchId(batch.getPaymentBatchId()).stream()
                .allMatch(p -> p.getStatus() == SupplierPaymentStatus.PAID || p.getStatus() == SupplierPaymentStatus.FAILED);
        PaymentBatchStatus status = done ? PaymentBatchStatus.COMPLETED : PaymentBatchStatus.FILE_CREATED;
        return status == batch.getStatus() ? batch : batchRepository.save(batch.withStatus(status));
    }
}
