package com.amane.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amane.domain.exception.DomainRuleViolationException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Exhaustive pure domain tests covering RN-001..004, RN-011, RN-027..028, RN-035, RN-039..042 (T-018, T-021).
 */
class AnimeEntryTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    @Test
    void createPreloadsEpisodeOneForCompletedMovieAndBlocksCompletedWhileAiring() {
        Anime movie = anime(AnimeFormat.MOVIE, 1, AiringStatus.FINISHED);
        AnimeEntry movieEntry = AnimeEntry.create(
                UUID.randomUUID(), UUID.randomUUID(), movie, WatchStatus.COMPLETED, 9, "Great film", NOW
        );
        assertThat(movieEntry.getStatus()).isEqualTo(WatchStatus.COMPLETED);
        assertThat(movieEntry.getEpisodesWatched()).isEqualTo(1); // RN-042
        assertThat(movieEntry.getScore()).isEqualTo(9);

        // RN-040: cannot add AIRING or undefined-episodes anime as COMPLETED
        Anime airing = anime(AnimeFormat.TV, null, AiringStatus.AIRING);
        assertThatThrownBy(() -> AnimeEntry.create(
                UUID.randomUUID(), UUID.randomUUID(), airing, WatchStatus.COMPLETED, null, null, NOW
        ))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "COMPLETION_NOT_ALLOWED_WHILE_AIRING");

        // RN-004: score out of 1..10 rejected
        assertThatThrownBy(() -> AnimeEntry.create(
                UUID.randomUUID(), UUID.randomUUID(), movie, WatchStatus.PLANNING, 11, null, NOW
        ))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_SCORE_RANGE");
    }

    @Test
    void progressHandlesAutoCompletionReversionAndBounds() {
        Anime tv12 = anime(AnimeFormat.TV, 12, AiringStatus.FINISHED);
        AnimeEntry entry = AnimeEntry.create(
                UUID.randomUUID(), UUID.randomUUID(), tv12, WatchStatus.PLANNING, null, null, NOW
        );

        // +1 from PLANNING -> WATCHING
        entry.applyProgress(tv12, ProgressMode.INCREMENT, null, NOW);
        assertThat(entry.getEpisodesWatched()).isEqualTo(1);
        assertThat(entry.getStatus()).isEqualTo(WatchStatus.WATCHING);

        // SET 12 -> auto COMPLETED (RN-003)
        entry.applyProgress(tv12, ProgressMode.SET, 12, NOW);
        assertThat(entry.getStatus()).isEqualTo(WatchStatus.COMPLETED);

        // +1 beyond totalEpisodes rejected (RN-002)
        assertThatThrownBy(() -> entry.applyProgress(tv12, ProgressMode.INCREMENT, null, NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "EPISODE_LIMIT_EXCEEDED");

        // -1 from COMPLETED reverts automatically to WATCHING (RN-027)
        entry.applyProgress(tv12, ProgressMode.DECREMENT, null, NOW);
        assertThat(entry.getEpisodesWatched()).isEqualTo(11);
        assertThat(entry.getStatus()).isEqualTo(WatchStatus.WATCHING);

        // Negative episodes rejected (RN-002)
        entry.applyProgress(tv12, ProgressMode.SET, 0, NOW);
        assertThatThrownBy(() -> entry.applyProgress(tv12, ProgressMode.DECREMENT, null, NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_EPISODE_COUNT");

        // SET with null episodes rejected
        assertThatThrownBy(() -> entry.applyProgress(tv12, ProgressMode.SET, null, NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "EPISODES_REQUIRED");
    }

    @Test
    void openEndedAiringAnimeIncrementsWithoutCapAndNeverAutoCompletes() {
        Anime onePiece = anime(AnimeFormat.TV, null, AiringStatus.AIRING);
        AnimeEntry entry = AnimeEntry.create(
                UUID.randomUUID(), UUID.randomUUID(), onePiece, WatchStatus.WATCHING, null, null, NOW
        );

        entry.applyProgress(onePiece, ProgressMode.SET, 1120, NOW);
        entry.applyProgress(onePiece, ProgressMode.INCREMENT, null, NOW);

        assertThat(entry.getEpisodesWatched()).isEqualTo(1121); // RN-039
        assertThat(entry.getStatus()).isEqualTo(WatchStatus.WATCHING); // RN-040

        // RN-035: rewatch disabled on open-ended anime
        assertThatThrownBy(() -> entry.startRewatch(onePiece, NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "REWATCH_NOT_ALLOWED");
    }

    @Test
    void rewatchLifecycleCompletesAndCancelsCorrectly() {
        Anime tv12 = anime(AnimeFormat.TV, 12, AiringStatus.FINISHED);
        AnimeEntry entry = AnimeEntry.create(
                UUID.randomUUID(), UUID.randomUUID(), tv12, WatchStatus.WATCHING, null, null, NOW
        );

        // Cannot start rewatch when not COMPLETED (RN-011)
        assertThatThrownBy(() -> entry.startRewatch(tv12, NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "REWATCH_REQUIRES_COMPLETED");

        // Complete first watch
        entry.applyProgress(tv12, ProgressMode.SET, 12, NOW);
        assertThat(entry.getRewatchCount()).isZero();

        // Start rewatch (RN-011)
        entry.startRewatch(tv12, NOW);
        assertThat(entry.isRewatchActive()).isTrue();
        assertThat(entry.getStatus()).isEqualTo(WatchStatus.WATCHING);
        assertThat(entry.getEpisodesWatched()).isZero();

        // Cancel rewatch mid-way (RN-028): restores COMPLETED & totalEpisodes, rewatchCount unchanged
        entry.applyProgress(tv12, ProgressMode.SET, 5, NOW);
        entry.cancelRewatch(tv12, NOW);
        assertThat(entry.isRewatchActive()).isFalse();
        assertThat(entry.getStatus()).isEqualTo(WatchStatus.COMPLETED);
        assertThat(entry.getEpisodesWatched()).isEqualTo(12);
        assertThat(entry.getRewatchCount()).isZero();

        // Canceling when not active throws
        assertThatThrownBy(() -> entry.cancelRewatch(tv12, NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "NO_ACTIVE_REWATCH");

        // Start rewatch and finish it -> rewatchCount becomes 1 (RN-011)
        entry.startRewatch(tv12, NOW);
        entry.applyProgress(tv12, ProgressMode.SET, 12, NOW);
        assertThat(entry.isRewatchActive()).isFalse();
        assertThat(entry.getStatus()).isEqualTo(WatchStatus.COMPLETED);
        assertThat(entry.getRewatchCount()).isEqualTo(1);
    }

    @Test
    void updateDetailsValidatesNotesScoreAndCompletion() {
        Anime tv12 = anime(AnimeFormat.TV, 12, AiringStatus.FINISHED);
        AnimeEntry entry = AnimeEntry.create(
                UUID.randomUUID(), UUID.randomUUID(), tv12, WatchStatus.WATCHING, null, null, NOW
        );

        entry.updateDetails(tv12, WatchStatus.COMPLETED, true, 10, true, "Masterpiece", NOW);
        assertThat(entry.getStatus()).isEqualTo(WatchStatus.COMPLETED);
        assertThat(entry.getEpisodesWatched()).isEqualTo(12);
        assertThat(entry.getScore()).isEqualTo(10);
        assertThat(entry.getNotes()).isEqualTo("Masterpiece");

        assertThatThrownBy(() -> entry.updateDetails(tv12, null, false, null, true, "x".repeat(501), NOW))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "NOTES_TOO_LONG");
    }

    private Anime anime(AnimeFormat format, Integer totalEpisodes, AiringStatus status) {
        return new Anime(
                UUID.randomUUID(), "Sample", format, totalEpisodes, 24, status,
                null, null, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of(), List.of(), null, null
        );
    }
}
