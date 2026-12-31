package com.amane.domain.model;

import java.math.BigDecimal;

/**
 * Raw community vote aggregate for a single episode (ADR-012 §2.3, RN-045).
 */
public record EpisodeScoreAggregate(
        int episodeNumber,
        long voteCount,
        BigDecimal averageScore
) {
}
