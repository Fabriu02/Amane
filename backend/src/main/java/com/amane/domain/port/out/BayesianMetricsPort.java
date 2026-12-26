package com.amane.domain.port.out;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persistence port for aggregating and storing Bayesian rewatch metrics in anime_metrics (RN-012, ADR-005).
 */
public interface BayesianMetricsPort {

    List<AnimeRewatchAggregate> findAllRewatchAggregates();

    void upsertRewatchMetric(
            UUID animeId,
            int completedCount,
            int rewatchedCount,
            BigDecimal rewatchIndex,
            Instant calculatedAt
    );

    record AnimeRewatchAggregate(
            UUID animeId,
            int completedCount,
            int rewatchedCount
    ) {
    }
}
