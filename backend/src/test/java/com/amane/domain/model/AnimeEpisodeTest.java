package com.amane.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amane.domain.exception.DomainRuleViolationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Pure domain tests for AnimeEpisode and AnimeEpisodeRating invariants (RN-004, RN-044, ADR-012).
 */
class AnimeEpisodeTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

    @Test
    void isAiredIsFalseWhenAnimeNotYetAiredOrDateInFuture() {
        AnimeEpisode futureEpisode = new AnimeEpisode(
                UUID.randomUUID(), UUID.randomUUID(), 5, "Ep 5", null,
                LocalDate.of(2026, 12, 27), false, false, new BigDecimal("7.50"), NOW
        );
        AnimeEpisode airedEpisode = new AnimeEpisode(
                UUID.randomUUID(), UUID.randomUUID(), 1, "Ep 1", null,
                LocalDate.of(2026, 12, 20), false, false, null, NOW
        );
        AnimeEpisode noDateEpisode = new AnimeEpisode(
                UUID.randomUUID(), UUID.randomUUID(), 2, null, null,
                null, false, false, null, NOW
        );

        assertThat(futureEpisode.isAired(AiringStatus.AIRING, TODAY)).isFalse();
        assertThat(futureEpisode.isAired(AiringStatus.NOT_YET_AIRED, TODAY)).isFalse();
        assertThat(airedEpisode.isAired(AiringStatus.FINISHED, TODAY)).isTrue();
        assertThat(futureEpisode.isAired(AiringStatus.FINISHED, TODAY)).isFalse();
        assertThat(noDateEpisode.isAired(AiringStatus.FINISHED, TODAY)).isTrue();
        assertThat(futureEpisode.isAired(AiringStatus.AIRING, null)).isTrue();
    }

    @Test
    void episodeConstructorsEnforcePositiveNumberAndAnimeId() {
        UUID animeId = UUID.randomUUID();
        assertThatThrownBy(() -> new AnimeEpisode(UUID.randomUUID(), animeId, 0, null, null, null, false, false, null, NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "EPISODE_OUT_OF_RANGE");
        assertThatThrownBy(() -> new AnimeEpisode(UUID.randomUUID(), null, 1, null, null, null, false, false, null, NOW))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void ratingValidatesScoreBoundsAndSupportsCopyWithScore() {
        UUID id = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        AnimeEpisodeRating rating = new AnimeEpisodeRating(id, userId, animeId, 3, 8, NOW, NOW);

        assertThat(rating.withScore(10, NOW.plusSeconds(60)).score()).isEqualTo(10);
        assertThat(rating.withScore(10, NOW.plusSeconds(60)).createdAt()).isEqualTo(NOW);

        assertThatThrownBy(() -> new AnimeEpisodeRating(id, userId, animeId, 3, 0, NOW, NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_EPISODE_SCORE");
        assertThatThrownBy(() -> new AnimeEpisodeRating(id, userId, animeId, 3, 11, NOW, NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_EPISODE_SCORE");
        assertThatThrownBy(() -> new AnimeEpisodeRating(id, userId, animeId, 0, 5, NOW, NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "EPISODE_OUT_OF_RANGE");
        assertThatThrownBy(() -> new AnimeEpisodeRating(null, userId, animeId, 1, 5, NOW, NOW))
                .isInstanceOf(NullPointerException.class);
    }
}
