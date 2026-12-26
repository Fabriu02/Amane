package com.amane.domain.model;

import java.math.BigDecimal;

/**
 * Community Bayesian rewatch metric snapshot for an anime (RN-012, openapi.yaml).
 */
public record RewatchMetric(
        BigDecimal rewatchIndex,
        int completedCount,
        String confidenceLabel
) {
    public static RewatchMetric empty() {
        return new RewatchMetric(null, 0, null);
    }
}
