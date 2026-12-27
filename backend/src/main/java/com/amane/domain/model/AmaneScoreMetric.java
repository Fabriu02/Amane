package com.amane.domain.model;

import java.math.BigDecimal;

/**
 * Community Bayesian score metric snapshot for an anime in Amane (ADR-004, ADR-009, C = 10).
 */
public record AmaneScoreMetric(
        BigDecimal amaneScore,
        int voteCount,
        String confidenceLabel
) {
    public static AmaneScoreMetric empty() {
        return new AmaneScoreMetric(null, 0, null);
    }

    public boolean isRepresentative() {
        return amaneScore != null && "REPRESENTATIVE_SAMPLE".equals(confidenceLabel);
    }
}
