package com.amane.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.AmaneScoreMetric;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.EpisodeCommunityScore;
import com.amane.domain.model.EpisodeScoreAggregate;
import com.amane.domain.model.ExternalIds;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Verifies Bayesian episode shrinkage C=5, prior resolution and confidence labels (RN-045, ADR-012).
 */
class BayesianEpisodeScoreCalculatorTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");
    private final BayesianEpisodeScoreCalculator calculator = new BayesianEpisodeScoreCalculator();

    @Test
    void resolvesPriorFromRepresentativeAmaneScoreThenGlobalScoreThenDefault() {
        Anime representative = anime(new BigDecimal("8.50"), new AmaneScoreMetric(new BigDecimal("8.80"), 10, "REPRESENTATIVE_SAMPLE"));
        Anime belowThreshold = anime(new BigDecimal("8.10"), new AmaneScoreMetric(new BigDecimal("9.90"), 9, "IN_CALIBRATION"));
        Anime noGlobal = anime(null, AmaneScoreMetric.empty());

        assertThat(calculator.resolvePrior(representative)).isEqualByComparingTo("8.80");
        assertThat(calculator.resolvePrior(belowThreshold)).isEqualByComparingTo("8.10");
        assertThat(calculator.resolvePrior(noGlobal)).isEqualByComparingTo("7.00");
        assertThat(calculator.resolvePrior(null)).isEqualByComparingTo("7.00");
    }

    @Test
    void calculatesShrinkageWithC5AndLabelsByVoteThreshold() {
        Anime anime = anime(new BigDecimal("8.00"), AmaneScoreMetric.empty());

        // v=5, R=9.0, M=8.0 -> (45 + 40) / 10 = 8.50
        EpisodeCommunityScore representative = calculator.calculate(5L, new BigDecimal("9.0"), anime);
        assertThat(representative.communityScore()).isEqualByComparingTo("8.50");
        assertThat(representative.confidenceLabel()).isEqualTo("REPRESENTATIVE_SAMPLE");
        assertThat(representative.voteCount()).isEqualTo(5L);

        // v=1, R=10.0, M=7.0 -> (10 + 35) / 6 = 7.50
        EpisodeCommunityScore calibration = calculator.calculate(1L, new BigDecimal("10.0"), null);
        assertThat(calibration.communityScore()).isEqualByComparingTo("7.50");
        assertThat(calibration.confidenceLabel()).isEqualTo("IN_CALIBRATION");
    }

    @Test
    void clampsScoreWithinOneToTenAndHandlesEmptyInputs() {
        Anime extremeLow = anime(new BigDecimal("1.00"), AmaneScoreMetric.empty());
        Anime extremeHigh = anime(new BigDecimal("10.00"), AmaneScoreMetric.empty());

        EpisodeCommunityScore low = calculator.calculate(100L, new BigDecimal("0.10"), extremeLow);
        assertThat(low.communityScore()).isEqualByComparingTo("1.00");
        assertThat(low.confidenceLabel()).isEqualTo("REPRESENTATIVE_SAMPLE");

        EpisodeCommunityScore high = calculator.calculate(100L, new BigDecimal("12.00"), extremeHigh);
        assertThat(high.communityScore()).isEqualByComparingTo("10.00");

        EpisodeCommunityScore noVotes = calculator.calculate(0L, null, extremeHigh);
        assertThat(noVotes.communityScore()).isNull();
        assertThat(noVotes.confidenceLabel()).isNull();
        assertThat(calculator.calculate(-3L, new BigDecimal("5.00"), extremeHigh).voteCount()).isZero();
        assertThat(calculator.calculate(new EpisodeScoreAggregate(2, 0L, null), extremeHigh).communityScore()).isNull();
        assertThat(calculator.calculate((EpisodeScoreAggregate) null, extremeHigh)).isEqualTo(EpisodeCommunityScore.empty());
    }

    private Anime anime(BigDecimal globalScore, AmaneScoreMetric metric) {
        return new Anime(
                UUID.randomUUID(), "Sousou no Frieren", AnimeFormat.TV, 28, 24, AiringStatus.FINISHED,
                AnimeSeason.FALL, 2023, null, null, globalScore, CatalogStatus.LINKED, NOW,
                new ExternalIds("154587", "52991"), List.of(), List.of(), List.of(), null, null, metric
        );
    }
}
