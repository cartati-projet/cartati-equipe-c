package com.bankati.issuer.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Tâche périodique : libère les provisions expirées et refuse les OTP jamais saisis. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "issuer.jobs", name = "enabled", havingValue = "true", matchIfMissing = true)
public class HoldExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(HoldExpiryJob.class);

    private final PaymentOperationsService operations;

    public HoldExpiryJob(PaymentOperationsService operations) {
        this.operations = operations;
    }

    @Scheduled(fixedDelayString = "${issuer.jobs.interval-ms:60000}")
    public void run() {
        int processed = operations.expireStale();
        if (processed > 0) {
            log.info("{} transaction(s) expirée(s) traitée(s)", processed);
        }
    }
}
