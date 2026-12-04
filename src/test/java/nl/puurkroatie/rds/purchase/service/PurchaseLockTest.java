package nl.puurkroatie.rds.purchase.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Het slot per organisatie: een tweede transactie wacht tot de eerste klaar is, zodat twee gelijktijdige verzoeken
 * (twee betaalruns, of een betaalrun en een koppeling) niet allebei hetzelfde termijn toewijzen.
 */
@SpringBootTest
class PurchaseLockTest {

    private static final UUID ORG_TECHPARTNER = UUID.fromString("a1000000-0000-0000-0000-000000000002");

    @Autowired
    private PurchaseLock lock;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void secondLockWaitsUntilTheFirstTransactionEnds() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> tx.executeWithoutResult(status -> {
                lock.lock(ORG_TECHPARTNER);
                locked.countDown();
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            assertTrue(locked.await(10, TimeUnit.SECONDS));

            Future<?> second = executor.submit(() -> tx.executeWithoutResult(status -> lock.lock(ORG_TECHPARTNER)));
            assertThrows(TimeoutException.class, () -> second.get(500, TimeUnit.MILLISECONDS), "Wacht op de eerste");

            release.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void onlyWithinATransaction() {
        assertThrows(IllegalTransactionStateException.class, () -> lock.lock(ORG_TECHPARTNER));
    }
}
