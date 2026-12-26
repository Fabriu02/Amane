package com.amane.application.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.port.out.BayesianMetricsPort;
import com.amane.domain.port.out.BayesianMetricsPort.AnimeRewatchAggregate;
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
        when(bayesianMetricsPort.findAllRewatchAggregates()).thenReturn(List.of());

        assertThat(job.recalculateRewatchMetrics()).isZero();
        verify(bayesianMetricsPort, never()).upsertRewatchMetric(any(), eq(0), eq(0), any(), any());
    }

    @Test
    void recalculatesAndUpsertsBayesianRewatchMetrics() {
        UUID anime1 = UUID.randomUUID();
        UUID anime2 = UUID.randomUUID();
        // Total completed = 20, total rewatched = 4 -> R_global = 20.00%
        when(bayesianMetricsPort.findAllRewatchAggregates()).thenReturn(List.of(
                new AnimeRewatchAggregate(anime1, 15, 3),
                new AnimeRewatchAggregate(anime2, 5, 1)
        ));

        int updated = job.recalculateRewatchMetrics();

        assertThat(updated).isEqualTo(2);
        verify(bayesianMetricsPort).upsertRewatchMetric(anime1, 15, 3, new BigDecimal("20.00"), NOW);
        verify(bayesianMetricsPort).upsertRewatchMetric(anime2, 5, 1, new BigDecimal("20.00"), NOW);
    }
}
