package com.amane.domain.policy;

import com.amane.domain.model.RewatchMetric;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Pure domain calculator for the Bayesian Shrinkage community rewatch index (RN-012, F-TRK-005).
 * Formula: (N_completed * R_observed + C * R_global) / (N_completed + C), with C = 15.
 */
public class BayesianMetricsCalculator {

    public static final int REGULARIZATION_C = 15;
    public static final String LABEL_IN_CALIBRATION = "IN_CALIBRATION";
    public static final String LABEL_REPRESENTATIVE = "REPRESENTATIVE_SAMPLE";

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    /**
     * Computes platform-wide prior rewatch rate R_global in percentage [0.00..100.00].
     */
    public BigDecimal computeGlobalPriorRate(long totalCompleted, long totalRewatched) {
        if (totalCompleted <= 0 || totalRewatched <= 0) {
            return ZERO;
        }
        BigDecimal clampedRewatched = BigDecimal.valueOf(Math.min(totalRewatched, totalCompleted));
        return clampedRewatched
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(totalCompleted), 4, RoundingMode.HALF_UP);
    }

    /**
     * Calculates regularized rewatch metric and confidence label for a single anime (RN-012).
     */
    public RewatchMetric calculateRewatchMetric(int completedCount, int rewatchedCount, BigDecimal globalPriorRate) {
        Objects.requireNonNull(globalPriorRate, "globalPriorRate must not be null");
        if (completedCount <= 0) {
            return RewatchMetric.empty();
        }

        int safeRewatched = Math.max(0, Math.min(rewatchedCount, completedCount));
        BigDecimal n = BigDecimal.valueOf(completedCount);
        BigDecimal c = BigDecimal.valueOf(REGULARIZATION_C);

        BigDecimal rObserved = BigDecimal.valueOf(safeRewatched)
                .multiply(HUNDRED)
                .divide(n, 6, RoundingMode.HALF_UP);

        BigDecimal numerator = n.multiply(rObserved).add(c.multiply(globalPriorRate));
        BigDecimal denominator = n.add(c);
        BigDecimal index = numerator.divide(denominator, 2, RoundingMode.HALF_UP);

        if (index.compareTo(BigDecimal.ZERO) < 0) {
            index = ZERO;
        } else if (index.compareTo(HUNDRED) > 0) {
            index = HUNDRED.setScale(2, RoundingMode.HALF_UP);
        }

        String label = completedCount < REGULARIZATION_C ? LABEL_IN_CALIBRATION : LABEL_REPRESENTATIVE;
        return new RewatchMetric(index, completedCount, label);
    }
}
