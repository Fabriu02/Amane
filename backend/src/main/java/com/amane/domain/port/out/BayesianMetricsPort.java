package com.amane.domain.port.out;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persistence port for aggregating and storing Bayesian rewatch and community score metrics
 * in anime_metrics (RN-012, ADR-004, ADR-005, ADR-009).
 */
public interface BayesianMetricsPort {

    List<AnimeCommunityAggregate> findAllCommunityAggregates();

    void upsertCommunityMetrics(
            UUID animeId,
            int completedCount,
            int rewatchedCount,
            BigDecimal rewatchIndex,
            BigDecimal amaneScore,
            int amaneScoreCount,
            Instant calculatedAt
    );

    record AnimeCommunityAggregate(
            UUID animeId,
            int completedCount,
            int rewatchedCount,
            int scoreVoteCount,
            long scoreSum
    ) {
    }
}
