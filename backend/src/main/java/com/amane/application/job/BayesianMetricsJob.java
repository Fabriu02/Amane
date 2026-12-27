package com.amane.application.job;

import com.amane.domain.model.AmaneScoreMetric;
import com.amane.domain.model.RewatchMetric;
import com.amane.domain.policy.BayesianMetricsCalculator;
import com.amane.domain.port.out.BayesianMetricsPort;
import com.amane.domain.port.out.BayesianMetricsPort.AnimeCommunityAggregate;
import com.amane.domain.port.out.ClockPort;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Periodically recalculates Bayesian community rewatch indices (C=15, RN-012) and
 * Top Comunitario de Amane scores (C=10, ADR-009) into anime_metrics.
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
        List<AnimeCommunityAggregate> aggregates = bayesianMetricsPort.findAllCommunityAggregates();
        if (aggregates.isEmpty()) {
            return 0;
        }

        long totalCompleted = 0;
        long totalRewatched = 0;
        long totalScoreVotes = 0;
        long totalScoreSum = 0;

        for (AnimeCommunityAggregate agg : aggregates) {
            totalCompleted += agg.completedCount();
            totalRewatched += agg.rewatchedCount();
            totalScoreVotes += agg.scoreVoteCount();
            totalScoreSum += agg.scoreSum();
        }

        BigDecimal globalPriorRate = calculator.computeGlobalPriorRate(totalCompleted, totalRewatched);
        BigDecimal globalPriorScore = calculator.computeGlobalPriorScore(totalScoreVotes, totalScoreSum);
        Instant now = clockPort.nowUtc();

        for (AnimeCommunityAggregate agg : aggregates) {
            RewatchMetric rewatch = calculator.calculateRewatchMetric(
                    agg.completedCount(),
                    agg.rewatchedCount(),
                    globalPriorRate
            );
            AmaneScoreMetric amaneScore = calculator.calculateAmaneScoreMetric(
                    agg.scoreVoteCount(),
                    agg.scoreSum(),
                    globalPriorScore
            );
            bayesianMetricsPort.upsertCommunityMetrics(
                    agg.animeId(),
                    agg.completedCount(),
                    agg.rewatchedCount(),
                    rewatch.rewatchIndex(),
                    amaneScore.amaneScore(),
                    agg.scoreVoteCount(),
                    now
            );
        }

        log.info("Recalculated Bayesian metrics for {} animes (R_global={}%, M_global={})",
                aggregates.size(), globalPriorRate, globalPriorScore);
        return aggregates.size();
    }
}
