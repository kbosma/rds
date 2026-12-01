package nl.puurkroatie.rds.booking.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Elke nacht: dieetwensen wissen waarvan de bewaartermijn voorbij is (zie {@link DietaryRetentionService}). */
@Component
public class DietaryRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(DietaryRetentionJob.class);

    private final DietaryRetentionService retentionService;

    public DietaryRetentionJob(DietaryRetentionService retentionService) {
        this.retentionService = retentionService;
    }

    @Scheduled(cron = "${app.dietary-retention.cron:0 30 2 * * *}", zone = "Europe/Amsterdam")
    public void nightly() {
        try {
            int purged = retentionService.purgeExpired();
            log.info("Dieetwensen gewist na de bewaartermijn: {} reiziger(s)", purged);
        } catch (RuntimeException e) {
            log.error("Wissen van dieetwensen na de bewaartermijn mislukt", e);
        }
    }
}
