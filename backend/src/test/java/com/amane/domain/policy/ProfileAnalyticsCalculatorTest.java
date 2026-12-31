package com.amane.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.policy.ProfileAnalyticsCalculator.EntryAnime;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.FormatStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.GenreStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ReleaseDecadeStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ScoreBucketView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.StudioStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.UserTrackerStatsView;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProfileAnalyticsCalculatorTest {

    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");
    private static final UUID USER_ID = UUID.randomUUID();

    private final ProfileAnalyticsCalculator calculator = new ProfileAnalyticsCalculator();

    @Test
    void computesMinutesWatchedWithExplicitDurationMovieFallbackAndRewatches() {
        Anime tvExplicit = anime(UUID.randomUUID(), AnimeFormat.TV, 12, 20, 2024, "Fantasy", List.of("Madhouse"));
        Anime movieNoDuration = anime(UUID.randomUUID(), AnimeFormat.MOVIE, 1, null, 2023, "Action", List.of("ufotable"));
        Anime tvNoDuration = anime(UUID.randomUUID(), AnimeFormat.TV, 24, null, 2022, "Drama", List.of("Kyoto Animation"));

        List<EntryAnime> items = List.of(
                pair(tvExplicit, WatchStatus.COMPLETED, 12, 1, 9),
                pair(movieNoDuration, WatchStatus.COMPLETED, 1, 0, 10),
                pair(tvNoDuration, WatchStatus.WATCHING, 5, 0, 8)
        );

        UserTrackerStatsView stats = calculator.calculate(items);

        // (12 + 1*12)*20 + (1+0)*90 + (5+0)*24 = 480 + 90 + 120 = 690
        assertThat(stats.totalMinutesWatched()).isEqualTo(690);
        assertThat(stats.totalEpisodesWatched()).isEqualTo(18);
        assertThat(stats.totalRewatches()).isEqualTo(1);
        assertThat(stats.scoredEntriesCount()).isEqualTo(3);
        assertThat(ProfileAnalyticsCalculator.estimateMinutes(
                pair(tvExplicit, WatchStatus.COMPLETED, 12, 1, 9).entry(), tvExplicit
        )).isEqualTo(480);
    }

    @Test
    void computesFullAnalyticsBreakdownForAllStatusesGenresStudiosFormatsAndDecades() {
        Anime a = anime(UUID.randomUUID(), AnimeFormat.TV, 12, 24, 2020,
                "Fantasy", "Adventure", List.of("Madhouse"));
        Anime b = anime(UUID.randomUUID(), AnimeFormat.MOVIE, 1, null, 2015,
                "Fantasy", List.of("Madhouse"));
        Anime c = anime(UUID.randomUUID(), AnimeFormat.TV, 24, 24, 1985,
                "Sci-Fi", List.of("Sunrise"));
        Anime d = animeWithStartDate(UUID.randomUUID(), AnimeFormat.OVA, null, 30, LocalDate.of(1995, 5, 1),
                List.of("Action", "Fantasy"), List.of("Bones"));
        Anime e = anime(UUID.randomUUID(), AnimeFormat.ONA, 6, 12, 2026,
                "Sci-Fi", List.of("Bones"));

        AnimeEntry completed = entry(a, WatchStatus.COMPLETED, 12, 1, 10);
        AnimeEntry watching = entry(b, WatchStatus.WATCHING, 1, 0, 8);
        AnimeEntry planning = entry(c, WatchStatus.PLANNING, 0, 0, null);
        AnimeEntry dropped = entry(d, WatchStatus.DROPPED, 2, 0, 3);
        AnimeEntry onHold = entry(e, WatchStatus.ON_HOLD, 3, 0, 7);

        UserTrackerStatsView stats = calculator.calculate(List.of(
                new EntryAnime(completed, a),
                new EntryAnime(watching, b),
                new EntryAnime(planning, c),
                new EntryAnime(dropped, d),
                new EntryAnime(onHold, e)
        ));

        assertThat(stats.totalEntries()).isEqualTo(5);
        assertThat(stats.watchingCount()).isEqualTo(1);
        assertThat(stats.completedCount()).isEqualTo(1);
        assertThat(stats.planningCount()).isEqualTo(1);
        assertThat(stats.onHoldCount()).isEqualTo(1);
        assertThat(stats.droppedCount()).isEqualTo(1);
        assertThat(stats.scoredEntriesCount()).isEqualTo(4);
        assertThat(stats.totalEpisodesWatched()).isEqualTo(18);
        assertThat(stats.totalMinutesWatched()).isEqualTo(762);
        assertThat(stats.totalRewatches()).isEqualTo(1);
        assertThat(stats.meanScore()).isEqualByComparingTo("7.00");
        assertThat(stats.completionRatePercent()).isEqualByComparingTo("25.00");

        assertThat(stats.scoreDistribution()).hasSize(10);
        assertThat(stats.scoreDistribution().stream().map(ScoreBucketView::score).toList())
                .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        assertThat(stats.scoreDistribution().get(2).count()).isEqualTo(1);
        assertThat(stats.scoreDistribution().get(6).count()).isEqualTo(1);
        assertThat(stats.scoreDistribution().get(7).count()).isEqualTo(1);
        assertThat(stats.scoreDistribution().get(9).count()).isEqualTo(1);
        assertThat(stats.scoreDistribution().get(0).count()).isZero();

        List<GenreStatView> genres = stats.topGenres();
        assertThat(genres).extracting(GenreStatView::genre)
                .containsExactly("Fantasy", "Adventure", "Action", "Sci-Fi");
        assertThat(genres.getFirst().count()).isEqualTo(3);
        assertThat(genres.getFirst().minutesWatched()).isEqualTo(726);
        assertThat(genres.getFirst().meanScore()).isEqualByComparingTo("7.00");
        assertThat(genres.get(1).minutesWatched()).isEqualTo(576);
        assertThat(genres.get(1).meanScore()).isEqualByComparingTo("10.00");
        assertThat(genres.get(2).meanScore()).isEqualByComparingTo("3.00");

        List<StudioStatView> studios = stats.topStudios();
        assertThat(studios).extracting(StudioStatView::studio).containsExactly("Madhouse", "Bones");
        assertThat(studios.getFirst().count()).isEqualTo(2);
        assertThat(studios.getFirst().meanScore()).isEqualByComparingTo("9.00");
        assertThat(studios.get(1).meanScore()).isEqualByComparingTo("5.00");

        List<FormatStatView> formats = stats.formatBreakdown();
        assertThat(formats).extracting(FormatStatView::format)
                .containsExactly(AnimeFormat.TV, AnimeFormat.MOVIE, AnimeFormat.OVA, AnimeFormat.ONA);
        assertThat(formats.getFirst().count()).isEqualTo(2);
        assertThat(formats.getFirst().minutesWatched()).isEqualTo(576);

        List<ReleaseDecadeStatView> decades = stats.releaseYearBreakdown();
        assertThat(decades).extracting(ReleaseDecadeStatView::decade)
                .containsExactly("2020s", "2010s", "1990s", "Classic");
        assertThat(decades.getFirst().count()).isEqualTo(2);
        assertThat(decades.getFirst().meanScore()).isEqualByComparingTo("8.50");
        assertThat(decades.get(3).meanScore()).isNull();
    }

    @Test
    void usesAllPlanningEntriesWhenNoStartedWorksExistAndReturnsEmptyFriendlyStats() {
        Anime p1 = anime(UUID.randomUUID(), AnimeFormat.TV, 12, 24, 2021, "Fantasy", List.of("Madhouse"));
        Anime p2 = anime(UUID.randomUUID(), AnimeFormat.TV, 12, 24, 2022, "Action", List.of("Bones"));
        UserTrackerStatsView planningOnly = calculator.calculate(List.of(
                pair(p1, WatchStatus.PLANNING, 0, 0, null),
                pair(p2, WatchStatus.PLANNING, 0, 0, null)
        ));

        assertThat(planningOnly.planningCount()).isEqualTo(2);
        assertThat(planningOnly.completionRatePercent()).isNull();
        assertThat(planningOnly.meanScore()).isNull();
        assertThat(planningOnly.topGenres()).hasSize(2);
        assertThat(planningOnly.topStudios()).hasSize(2);

        UserTrackerStatsView empty = calculator.calculate(List.of());
        assertThat(empty.totalEntries()).isZero();
        assertThat(empty.scoreDistribution()).hasSize(10);
        assertThat(empty.completionRatePercent()).isNull();
        assertThat(empty.topGenres()).isEmpty();

        UserTrackerStatsView nullInput = calculator.calculate(null);
        assertThat(nullInput.totalEntries()).isZero();
    }

    @Test
    void limitsTopGenresToEightAndTopStudiosToFiveWithAlphabeticalTieBreak() {
        List<EntryAnime> items = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Anime anime = anime(
                    UUID.randomUUID(), AnimeFormat.TV, 1, 24, 2020,
                    "Genre" + (char) ('J' - i), List.of("Studio" + (char) ('J' - i))
            );
            items.add(pair(anime, WatchStatus.WATCHING, 1, 0, 8));
        }
        UserTrackerStatsView stats = calculator.calculate(items);

        assertThat(stats.topGenres()).hasSize(8);
        assertThat(stats.topStudios()).hasSize(5);
        // All have equal counts/minutes/scores -> alphabetical order
        assertThat(stats.topGenres().getFirst().genre()).isEqualTo("GenreA");
        assertThat(stats.topStudios().getFirst().studio()).isEqualTo("StudioA");
    }

    private EntryAnime pair(Anime anime, WatchStatus status, int episodes, int rewatches, Integer score) {
        return new EntryAnime(entry(anime, status, episodes, rewatches, score), anime);
    }

    private AnimeEntry entry(Anime anime, WatchStatus status, int episodes, int rewatches, Integer score) {
        return new AnimeEntry(
                UUID.randomUUID(), USER_ID, anime.id(), status, episodes, rewatches, false, score, null,
                0L, NOW, NOW
        );
    }

    private Anime anime(
            UUID id,
            AnimeFormat format,
            Integer totalEpisodes,
            Integer durationMinutes,
            Integer seasonYear,
            String genre,
            List<String> studios
    ) {
        return anime(id, format, totalEpisodes, durationMinutes, seasonYear, genre, List.of(), studios);
    }

    private Anime anime(
            UUID id,
            AnimeFormat format,
            Integer totalEpisodes,
            Integer durationMinutes,
            Integer seasonYear,
            String genre,
            String secondGenre,
            List<String> studios
    ) {
        return anime(id, format, totalEpisodes, durationMinutes, seasonYear, genre, List.of(secondGenre), studios);
    }

    private Anime anime(
            UUID id,
            AnimeFormat format,
            Integer totalEpisodes,
            Integer durationMinutes,
            Integer seasonYear,
            String genre,
            List<String> genres,
            List<String> studios
    ) {
        List<String> allGenres = new ArrayList<>();
        allGenres.add(genre);
        allGenres.addAll(genres);
        return animeWithStartDate(id, format, totalEpisodes, durationMinutes, null, allGenres, studios, seasonYear);
    }

    private Anime animeWithStartDate(
            UUID id,
            AnimeFormat format,
            Integer totalEpisodes,
            Integer durationMinutes,
            LocalDate startDate,
            List<String> genres,
            List<String> studios
    ) {
        return animeWithStartDate(id, format, totalEpisodes, durationMinutes, startDate, genres, studios, null);
    }

    private Anime animeWithStartDate(
            UUID id,
            AnimeFormat format,
            Integer totalEpisodes,
            Integer durationMinutes,
            LocalDate startDate,
            List<String> genres,
            List<String> studios,
            Integer seasonYear
    ) {
        return new Anime(
                id, "Title", format, totalEpisodes, durationMinutes, AiringStatus.FINISHED,
                null, seasonYear, startDate, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), genres, studios, null, null
        );
    }
}
