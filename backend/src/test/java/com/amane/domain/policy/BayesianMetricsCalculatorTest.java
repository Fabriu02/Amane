package com.amane.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.amane.domain.model.AmaneScoreMetric;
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
        BigDecimal prior = calculator.computeGlobalPriorRate(100, 20);
        assertThat(prior).isEqualByComparingTo(new BigDecimal("20.0000"));

        RewatchMetric metric = calculator.calculateRewatchMetric(1, 1, prior);
        assertThat(metric.rewatchIndex()).isEqualByComparingTo(new BigDecimal("25.00"));
        assertThat(metric.completedCount()).isEqualTo(1);
        assertThat(metric.confidenceLabel()).isEqualTo(BayesianMetricsCalculator.LABEL_IN_CALIBRATION);
    }

    @Test
    void marksRepresentativeSampleWhenCompletedReachesThresholdC() {
        RewatchMetric metric = calculator.calculateRewatchMetric(15, 9, new BigDecimal("20.00"));
        assertThat(metric.rewatchIndex()).isEqualByComparingTo(new BigDecimal("40.00"));
        assertThat(metric.completedCount()).isEqualTo(15);
        assertThat(metric.confidenceLabel()).isEqualTo(BayesianMetricsCalculator.LABEL_REPRESENTATIVE);
    }

    @Test
    void calculatesBayesianAmaneCommunityScoreWithThresholdTen() {
        assertThat(calculator.calculateAmaneScoreMetric(0, 0, new BigDecimal("7.50")).amaneScore()).isNull();

        BigDecimal globalMean = calculator.computeGlobalPriorScore(100, 800); // 8.0000
        assertThat(globalMean).isEqualByComparingTo(new BigDecimal("8.0000"));

        // 5 votes summing 50 (avg 10.0), C=10, M_global=8.0 -> (50 + 80) / 15 = 8.67 (IN_CALIBRATION)
        AmaneScoreMetric calibrating = calculator.calculateAmaneScoreMetric(5, 50, globalMean);
        assertThat(calibrating.amaneScore()).isEqualByComparingTo(new BigDecimal("8.67"));
        assertThat(calibrating.confidenceLabel()).isEqualTo(BayesianMetricsCalculator.LABEL_IN_CALIBRATION);
        assertThat(calibrating.isRepresentative()).isFalse();

        // 10 votes summing 90 (avg 9.0), C=10, M_global=8.0 -> (90 + 80) / 20 = 8.50 (REPRESENTATIVE_SAMPLE)
        AmaneScoreMetric representative = calculator.calculateAmaneScoreMetric(10, 90, globalMean);
        assertThat(representative.amaneScore()).isEqualByComparingTo(new BigDecimal("8.50"));
        assertThat(representative.confidenceLabel()).isEqualTo(BayesianMetricsCalculator.LABEL_REPRESENTATIVE);
        assertThat(representative.isRepresentative()).isTrue();
    }
}
