package com.amane.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.policy.AffinityCompatibilityCalculator.CompatibilityResult;
import com.amane.domain.policy.ProfileAnalyticsCalculator.EntryAnime;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AffinityCompatibilityCalculatorTest {

    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");
    private static final UUID USER_A = UUID.randomUUID();
    private static final UUID USER_B = UUID.randomUUID();

    private final AffinityCompatibilityCalculator calculator = new AffinityCompatibilityCalculator();

    @Test
    void returnsHighCompatibilityWhenSharedAnimesHaveIdenticalScores() {
        Anime shared1 = anime("Frieren", "Fantasy", "Adventure");
        Anime shared2 = anime("Steins;Gate", "Sci-Fi", "Thriller");

        CompatibilityResult result = calculator.calculate(
                List.of(pair(USER_A, shared1, WatchStatus.COMPLETED, 10), pair(USER_A, shared2, WatchStatus.COMPLETED, 9)),
                List.of(pair(USER_B, shared1, WatchStatus.COMPLETED, 10), pair(USER_B, shared2, WatchStatus.COMPLETED, 9))
        );

        assertThat(result.compatibilityPercent()).isBetween(95, 100);
        assertThat(result.sharedAnimesCount()).isEqualTo(2);
    }

    @Test
    void returnsLowCompatibilityWhenSharedAnimesHaveOppositeScores() {
        Anime shared1 = anime("Frieren", "Fantasy");
        Anime shared2 = anime("Steins;Gate", "Fantasy");

        CompatibilityResult result = calculator.calculate(
                List.of(pair(USER_A, shared1, WatchStatus.COMPLETED, 10), pair(USER_A, shared2, WatchStatus.COMPLETED, 10)),
                List.of(pair(USER_B, shared1, WatchStatus.DROPPED, 1), pair(USER_B, shared2, WatchStatus.DROPPED, 1))
        );

        assertThat(result.compatibilityPercent()).isEqualTo(30);
        assertThat(result.sharedAnimesCount()).isEqualTo(2);
    }

    @Test
    void computesGenreOverlapOnlyWhenListsShareGenresButNoAnimes() {
        Anime viewerAnime = anime("Mushishi", "Slice of Life", "Fantasy");
        Anime ownerAnime = anime("Natsume", "Slice of Life", "Fantasy");

        CompatibilityResult result = calculator.calculate(
                List.of(pair(USER_A, viewerAnime, WatchStatus.COMPLETED, 9)),
                List.of(pair(USER_B, ownerAnime, WatchStatus.COMPLETED, 9))
        );

        // genreCosine = 1, jaccard = 0 -> tasteOverlap = 0.70 -> 70%
        assertThat(result.compatibilityPercent()).isEqualTo(70);
        assertThat(result.sharedAnimesCount()).isZero();
    }

    @Test
    void returnsNullWhenEitherListIsEmptyOrNoComparableDataExists() {
        Anime anime = anime("Frieren", "Fantasy");

        CompatibilityResult viewerEmpty = calculator.calculate(
                List.of(),
                List.of(pair(USER_B, anime, WatchStatus.COMPLETED, 9))
        );
        assertThat(viewerEmpty.compatibilityPercent()).isNull();
        assertThat(viewerEmpty.sharedAnimesCount()).isZero();

        CompatibilityResult ownerEmpty = calculator.calculate(
                List.of(pair(USER_A, anime, WatchStatus.COMPLETED, 9)),
                List.of()
        );
        assertThat(ownerEmpty.compatibilityPercent()).isNull();

        CompatibilityResult nullLists = calculator.calculate(null, null);
        assertThat(nullLists.compatibilityPercent()).isNull();

        Anime viewerGenre = anime("Frieren", "Fantasy");
        Anime ownerGenre = anime("Steins;Gate", "Sci-Fi");
        CompatibilityResult disjoint = calculator.calculate(
                List.of(pair(USER_A, viewerGenre, WatchStatus.COMPLETED, 9)),
                List.of(pair(USER_B, ownerGenre, WatchStatus.COMPLETED, 9))
        );
        assertThat(disjoint.compatibilityPercent()).isNull();
        assertThat(disjoint.sharedAnimesCount()).isZero();
    }

    @Test
    void appliesGenreWeightsAndSingleSharedScoreFormula() {
        Anime shared = anime("Frieren", "Action");
        Anime dropped = anime("Bleach", "Drama");
        Anime planning = anime("One Piece", "Comedy");
        Anime midScore = anime("Naruto", "Mecha");

        CompatibilityResult result = calculator.calculate(
                List.of(
                        pair(USER_A, shared, WatchStatus.WATCHING, 8),
                        pair(USER_A, dropped, WatchStatus.DROPPED, 9),
                        pair(USER_A, planning, WatchStatus.PLANNING, 10),
                        pair(USER_A, midScore, WatchStatus.WATCHING, 5)
                ),
                List.of(
                        pair(USER_B, shared, WatchStatus.WATCHING, 8),
                        pair(USER_B, dropped, WatchStatus.DROPPED, null),
                        pair(USER_B, anime("Devilman", "Comedy"), WatchStatus.WATCHING, 2),
                        pair(USER_B, anime("Gundam", "Mecha"), WatchStatus.WATCHING, 6)
                )
        );

        assertThat(result.sharedAnimesCount()).isEqualTo(2);
        assertThat(result.compatibilityPercent()).isEqualTo(81);
    }

    @Test
    void excludesPlanningEntriesWhenStartedWorksExistAndScoresTwoSharedWorks() {
        Anime planned = anime("Planned", "Fantasy");
        Anime shared1 = anime("Frieren", "Fantasy");
        Anime shared2 = anime("Steins;Gate", "Sci-Fi");

        CompatibilityResult result = calculator.calculate(
                List.of(
                        pair(USER_A, planned, WatchStatus.PLANNING, null),
                        pair(USER_A, shared1, WatchStatus.COMPLETED, 10),
                        pair(USER_A, shared2, WatchStatus.COMPLETED, 7)
                ),
                List.of(
                        pair(USER_B, planned, WatchStatus.PLANNING, null),
                        pair(USER_B, shared1, WatchStatus.COMPLETED, 9),
                        pair(USER_B, shared2, WatchStatus.COMPLETED, 8)
                )
        );

        assertThat(result.sharedAnimesCount()).isEqualTo(2);
        // scoreSimilarity = 1 - ((1 + 1)/9)/2 = 0.8889; taste = 0.7*1 + 0.3*1 = 1.0
        // raw = 0.7*0.8889 + 0.3*1 = 0.9222 -> 92%
        assertThat(result.compatibilityPercent()).isEqualTo(92);
    }

    @Test
    void evaluatesPlanningOnlyListsWhenNoStartedWorksExist() {
        Anime planned = anime("Planned", "Fantasy");
        CompatibilityResult result = calculator.calculate(
                List.of(pair(USER_A, planned, WatchStatus.PLANNING, null)),
                List.of(pair(USER_B, planned, WatchStatus.PLANNING, null))
        );

        assertThat(result.sharedAnimesCount()).isEqualTo(1);
        // taste = 0.7*1 + 0.3*1 = 1.0 -> 100%
        assertThat(result.compatibilityPercent()).isEqualTo(100);
    }

    private EntryAnime pair(UUID userId, Anime anime, WatchStatus status, Integer score) {
        AnimeEntry entry = new AnimeEntry(
                UUID.randomUUID(), userId, anime.id(), status, 1, 0, false, score, null, 0L, NOW, NOW
        );
        return new EntryAnime(entry, anime);
    }

    private Anime anime(String title, String... genres) {
        return new Anime(
                UUID.randomUUID(), title, AnimeFormat.TV, 12, 24, AiringStatus.FINISHED,
                null, 2024, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of(genres), List.of(), null, null
        );
    }
}
