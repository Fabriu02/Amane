package com.amane.infrastructure.adapter.in.scheduler;

import com.amane.application.job.BayesianMetricsJob;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodic scheduler recalculating Bayesian rewatch metrics every 6 hours UTC (architect.md §6.5, RN-012).
 */
@Component
public class BayesianMetricsScheduler {

    private final BayesianMetricsJob bayesianMetricsJob;

    public BayesianMetricsScheduler(BayesianMetricsJob bayesianMetricsJob) {
        this.bayesianMetricsJob = bayesianMetricsJob;
    }

    @Scheduled(cron = "0 0 */6 * * *", zone = "UTC")
    public void runBayesianMetricsRecalculation() {
        bayesianMetricsJob.recalculateRewatchMetrics();
    }
}
