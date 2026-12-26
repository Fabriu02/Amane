package com.amane.infrastructure.adapter.in.scheduler;

import com.amane.application.job.GdprPurgeJob;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily UTC scheduler triggering irreversible GDPR purges (architect.md §6.5, RN-022).
 */
@Component
public class GdprPurgeScheduler {

    private final GdprPurgeJob gdprPurgeJob;

    public GdprPurgeScheduler(GdprPurgeJob gdprPurgeJob) {
        this.gdprPurgeJob = gdprPurgeJob;
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "UTC")
    public void runDailyPurge() {
        gdprPurgeJob.purgeExpiredAccounts();
    }
}
