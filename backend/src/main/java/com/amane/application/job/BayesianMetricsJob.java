package com.amane.application.job;

import com.amane.domain.model.RewatchMetric;
import com.amane.domain.policy.BayesianMetricsCalculator;
import com.amane.domain.port.out.BayesianMetricsPort;
import com.amane.domain.port.out.BayesianMetricsPort.AnimeRewatchAggregate;
import com.amane.domain.port.out.ClockPort;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Periodically recalculates Bayesian community rewatch indices into anime_metrics (RN-012, architect.md §6.5).
 */
@Service
public class BayesianMetricsJob {

    private static final Logger log = LoggerFactory.getLogger(BayesianMetricsJob.class);

    private final BayesianMetricsPort bayesianMetricsPort;
    private final ClockPort clockPort;
    private final BayesianMetricsCalculator calculator = new BayesianMetricsCalculator();

    public BayesianMetricsJob(BayesianMetricsPort bayesianMetricsPort, ClockPort clockPort) {
        this.bayesianMetricsPort = bayesianMetricsPort;
        this.clockPort = clockPort;
    }

    @Transactional
    public int recalculateRewatchMetrics() {
        List<AnimeRewatchAggregate> aggregates = bayesianMetricsPort.findAllRewatchAggregates();
        if (aggregates.isEmpty()) {
            return 0;
        }

        long totalCompleted = 0;
        long totalRewatched = 0;
        for (AnimeRewatchAggregate agg : aggregates) {
            totalCompleted += agg.completedCount();
            totalRewatched += agg.rewatchedCount();
        }

        BigDecimal globalPriorRate = calculator.computeGlobalPriorRate(totalCompleted, totalRewatched);
        Instant now = clockPort.nowUtc();

        for (AnimeRewatchAggregate agg : aggregates) {
            RewatchMetric metric = calculator.calculateRewatchMetric(
                    agg.completedCount(),
                    agg.rewatchedCount(),
                    globalPriorRate
            );
            bayesianMetricsPort.upsertRewatchMetric(
                    agg.animeId(),
                    agg.completedCount(),
                    agg.rewatchedCount(),
                    metric.rewatchIndex(),
                    now
            );
        }

        log.info("Recalculated Bayesian rewatch metrics for {} animes (R_global={}%)", aggregates.size(), globalPriorRate);
        return aggregates.size();
    }
}
