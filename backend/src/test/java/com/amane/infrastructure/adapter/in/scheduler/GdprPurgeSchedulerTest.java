package com.amane.infrastructure.adapter.in.scheduler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.amane.application.job.GdprPurgeJob;
import org.junit.jupiter.api.Test;

class GdprPurgeSchedulerTest {

    @Test
    void delegatesDailyPurgeToApplicationJob() {
        GdprPurgeJob job = mock(GdprPurgeJob.class);
        GdprPurgeScheduler scheduler = new GdprPurgeScheduler(job);

        scheduler.runDailyPurge();

        verify(job).purgeExpiredAccounts();
    }
}
