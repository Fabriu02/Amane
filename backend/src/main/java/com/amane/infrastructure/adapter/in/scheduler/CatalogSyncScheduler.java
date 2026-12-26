package com.amane.infrastructure.adapter.in.scheduler;

import com.amane.application.job.CatalogSyncJob;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodic scheduler triggering scoped L2 catalog refreshes (ADR-003).
 */
@Component
public class CatalogSyncScheduler {

    private final CatalogSyncJob catalogSyncJob;

    public CatalogSyncScheduler(CatalogSyncJob catalogSyncJob) {
        this.catalogSyncJob = catalogSyncJob;
    }

    @Scheduled(cron = "0 15 */2 * * *", zone = "UTC")
    public void runCatalogSync() {
        catalogSyncJob.syncTrackedStaleAnimes();
    }
}
