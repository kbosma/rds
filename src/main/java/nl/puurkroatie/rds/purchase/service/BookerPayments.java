package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.bookingstatus.service.PaymentStates;
import nl.puurkroatie.rds.mollie.entity.MolliePaymentStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/** Wat de boeker voor een boeking heeft betaald: de som van de Mollie-betalingen met status betaald. */
@Component
public class BookerPayments {

    private final PaymentStates paymentStates;

    public BookerPayments(PaymentStates paymentStates) {
        this.paymentStates = paymentStates;
    }

    public BigDecimal received(UUID bookingId) {
        return paymentStates.ofBooking(bookingId).stream()
                .filter(s -> s.status() == MolliePaymentStatus.PAID)
                .map(s -> s.payment().getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
