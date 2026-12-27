package com.amane.domain.policy;

import com.amane.domain.model.AmaneScoreMetric;
import com.amane.domain.model.RewatchMetric;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Pure domain calculator for Bayesian Shrinkage community metrics:
 * - Rewatch Index (RN-012, C = 15)
 * - Amane Community Score / Top Amane (ADR-004, ADR-009, C = 10)
 */
public class BayesianMetricsCalculator {

    public static final int REGULARIZATION_C = 15;
    public static final int SCORE_REGULARIZATION_C = 10;
    public static final String LABEL_IN_CALIBRATION = "IN_CALIBRATION";
    public static final String LABEL_REPRESENTATIVE = "REPRESENTATIVE_SAMPLE";

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TEN = BigDecimal.TEN.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal ONE = BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal DEFAULT_SCORE_PRIOR = new BigDecimal("7.0000");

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

    /**
     * Computes platform-wide prior score M_global on [1.00..10.00] scale (ADR-009).
     */
    public BigDecimal computeGlobalPriorScore(long totalScoreVotes, long totalScoreSum) {
        if (totalScoreVotes <= 0 || totalScoreSum <= 0) {
            return DEFAULT_SCORE_PRIOR;
        }
        return BigDecimal.valueOf(totalScoreSum)
                .divide(BigDecimal.valueOf(totalScoreVotes), 4, RoundingMode.HALF_UP);
    }

    /**
     * Calculates Bayesian Amane Community Score: (v * R_anime + C * M_global) / (v + C) with C = 10 (ADR-009).
     */
    public AmaneScoreMetric calculateAmaneScoreMetric(int voteCount, long scoreSum, BigDecimal globalPriorScore) {
        Objects.requireNonNull(globalPriorScore, "globalPriorScore must not be null");
        if (voteCount <= 0 || scoreSum <= 0) {
            return AmaneScoreMetric.empty();
        }

        BigDecimal v = BigDecimal.valueOf(voteCount);
        BigDecimal c = BigDecimal.valueOf(SCORE_REGULARIZATION_C);

        // v * R_anime == scoreSum directly without intermediate precision loss
        BigDecimal numerator = BigDecimal.valueOf(scoreSum).add(c.multiply(globalPriorScore));
        BigDecimal denominator = v.add(c);
        BigDecimal score = numerator.divide(denominator, 2, RoundingMode.HALF_UP);

        if (score.compareTo(ONE) < 0) {
            score = ONE;
        } else if (score.compareTo(TEN) > 0) {
            score = TEN;
        }

        String label = voteCount < SCORE_REGULARIZATION_C ? LABEL_IN_CALIBRATION : LABEL_REPRESENTATIVE;
        return new AmaneScoreMetric(score, voteCount, label);
    }
}
