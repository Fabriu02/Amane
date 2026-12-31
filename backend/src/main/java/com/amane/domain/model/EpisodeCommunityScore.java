package com.amane.domain.model;

import java.math.BigDecimal;

/**
 * Bayesian community score result for an episode (ADR-012 §2.3, RN-045).
 */
public record EpisodeCommunityScore(
        BigDecimal communityScore,
        long voteCount,
        String confidenceLabel
) {
    public static EpisodeCommunityScore empty() {
        return new EpisodeCommunityScore(null, 0, null);
    }
}
