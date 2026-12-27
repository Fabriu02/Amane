package com.amane.application.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.port.out.BayesianMetricsPort;
import com.amane.domain.port.out.BayesianMetricsPort.AnimeCommunityAggregate;
import com.amane.domain.port.out.ClockPort;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BayesianMetricsJobTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    private BayesianMetricsPort bayesianMetricsPort;
    private BayesianMetricsJob job;

    @BeforeEach
    void setUp() {
        bayesianMetricsPort = mock(BayesianMetricsPort.class);
        ClockPort clockPort = () -> NOW;
        job = new BayesianMetricsJob(bayesianMetricsPort, clockPort);
    }

    @Test
    void returnsZeroWhenNoAggregatesExist() {
        when(bayesianMetricsPort.findAllCommunityAggregates()).thenReturn(List.of());

        assertThat(job.recalculateRewatchMetrics()).isZero();
        verify(bayesianMetricsPort, never()).upsertCommunityMetrics(any(), eq(0), eq(0), any(), any(), eq(0), any());
    }

    @Test
    void recalculatesAndUpsertsBothRewatchAndCommunityScores() {
        UUID anime1 = UUID.randomUUID();
        UUID anime2 = UUID.randomUUID();
        // Total completed = 20, rewatched = 4 -> R_global = 20.00%
        // Total votes = 20, score sum = 170 -> M_global = 8.5000
        when(bayesianMetricsPort.findAllCommunityAggregates()).thenReturn(List.of(
                new AnimeCommunityAggregate(anime1, 15, 3, 10, 95), // (95 + 85)/20 = 9.00
                new AnimeCommunityAggregate(anime2, 5, 1, 10, 75)   // (75 + 85)/20 = 8.00
        ));

        int updated = job.recalculateRewatchMetrics();

        assertThat(updated).isEqualTo(2);
        verify(bayesianMetricsPort).upsertCommunityMetrics(
                anime1, 15, 3, new BigDecimal("20.00"), new BigDecimal("9.00"), 10, NOW
        );
        verify(bayesianMetricsPort).upsertCommunityMetrics(
                anime2, 5, 1, new BigDecimal("20.00"), new BigDecimal("8.00"), 10, NOW
        );
    }
}
