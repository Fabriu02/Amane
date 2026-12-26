package com.amane.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.amane.domain.model.RewatchMetric;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class BayesianMetricsCalculatorTest {

    private final BayesianMetricsCalculator calculator = new BayesianMetricsCalculator();

    @Test
    void returnsEmptyMetricWhenCompletedCountIsZero() {
        RewatchMetric metric = calculator.calculateRewatchMetric(0, 0, new BigDecimal("20.00"));
        assertThat(metric.rewatchIndex()).isNull();
        assertThat(metric.completedCount()).isZero();
        assertThat(metric.confidenceLabel()).isNull();
    }

    @Test
    void dampensSmallSampleTowardGlobalPriorWithInCalibrationLabel() {
        // N=1, rewatched=1 -> R_obs=100%, R_global=20%, C=15
        // (1*100 + 15*20) / (1 + 15) = 400 / 16 = 25.00%
        BigDecimal prior = calculator.computeGlobalPriorRate(100, 20);
        assertThat(prior).isEqualByComparingTo(new BigDecimal("20.0000"));

        RewatchMetric metric = calculator.calculateRewatchMetric(1, 1, prior);
        assertThat(metric.rewatchIndex()).isEqualByComparingTo(new BigDecimal("25.00"));
        assertThat(metric.completedCount()).isEqualTo(1);
        assertThat(metric.confidenceLabel()).isEqualTo(BayesianMetricsCalculator.LABEL_IN_CALIBRATION);
    }

    @Test
    void marksRepresentativeSampleWhenCompletedReachesThresholdC() {
        // N=15, rewatched=9 -> R_obs=60%, R_global=20%, C=15
        // (15*60 + 15*20) / 30 = 1200 / 30 = 40.00%
        RewatchMetric metric = calculator.calculateRewatchMetric(15, 9, new BigDecimal("20.00"));
        assertThat(metric.rewatchIndex()).isEqualByComparingTo(new BigDecimal("40.00"));
        assertThat(metric.completedCount()).isEqualTo(15);
        assertThat(metric.confidenceLabel()).isEqualTo(BayesianMetricsCalculator.LABEL_REPRESENTATIVE);
    }
}
