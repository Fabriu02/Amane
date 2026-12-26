package com.amane.infrastructure.adapter.in.scheduler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.amane.application.job.CatalogSyncJob;
import org.junit.jupiter.api.Test;

class CatalogSyncSchedulerTest {

    @Test
    void delegatesCatalogSyncToJob() {
        CatalogSyncJob job = mock(CatalogSyncJob.class);
        CatalogSyncScheduler scheduler = new CatalogSyncScheduler(job);

        scheduler.runCatalogSync();

        verify(job).syncTrackedStaleAnimes();
    }
}
