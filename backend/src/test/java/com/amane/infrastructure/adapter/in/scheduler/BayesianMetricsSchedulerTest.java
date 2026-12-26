package com.amane.infrastructure.adapter.in.scheduler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.amane.application.job.BayesianMetricsJob;
import org.junit.jupiter.api.Test;

class BayesianMetricsSchedulerTest {

    @Test
    void delegatesRecalculationToJob() {
        BayesianMetricsJob job = mock(BayesianMetricsJob.class);
        BayesianMetricsScheduler scheduler = new BayesianMetricsScheduler(job);

        scheduler.runBayesianMetricsRecalculation();

        verify(job).recalculateRewatchMetrics();
    }
}
