package com.amane.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.AmaneScoreMetric;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEpisode;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ExternalEpisodeData;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase.AnimeEpisodesOverview;
import com.amane.domain.port.in.tracker.ManageAnimeEpisodeRatingUseCase.AnimeEpisodeView;
import com.amane.domain.port.out.AnimeEpisodeCatalogPort;
import com.amane.domain.port.out.AnimeEpisodeCatalogPort.EpisodeFetchResult;
import com.amane.domain.port.out.AnimeEpisodeRatingRepositoryPort;
import com.amane.domain.port.out.AnimeEpisodeRatingRepositoryPort.EpisodeVoteStats;
import com.amane.domain.port.out.AnimeEpisodeRepositoryPort;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * TDD suite for EpisodeService covering hybrid sync, Bayesian score aggregation, pagination,
 * deterministic fallback and rating lifecycle (F-TRK-008..009, RN-044..045, ADR-012).
 */
class EpisodeServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

    private AnimeRepositoryPort animeRepositoryPort;
    private AnimeEpisodeCatalogPort catalogPort;
    private AnimeEpisodeRepositoryPort episodeRepositoryPort;
    private AnimeEpisodeRatingRepositoryPort ratingRepositoryPort;
    private EpisodeService service;

    @BeforeEach
    void setUp() {
        animeRepositoryPort = mock(AnimeRepositoryPort.class);
        catalogPort = mock(AnimeEpisodeCatalogPort.class);
        episodeRepositoryPort = mock(AnimeEpisodeRepositoryPort.class);
        ratingRepositoryPort = mock(AnimeEpisodeRatingRepositoryPort.class);
        ClockPort clock = () -> NOW;
        service = new EpisodeService(
                animeRepositoryPort,
                catalogPort,
                episodeRepositoryPort,
                ratingRepositoryPort,
                clock
        );
    }

    @Test
    void returnsHeatmapPageAndBayesianSummaryFromFreshCachedEpisodes() {
        UUID animeId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.FINISHED, 3, CatalogStatus.LINKED, new ExternalIds("154587", "52991"),
                new BigDecimal("8.00"), AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.of(NOW.minusSeconds(3600)));
        List<AnimeEpisode> episodes = List.of(
                episode(animeId, 1, "Ep 1", LocalDate.of(2026, 12, 1), false, false, new BigDecimal("8.10")),
                episode(animeId, 2, "Ep 2", LocalDate.of(2026, 12, 8), true, false, new BigDecimal("9.20")),
                episode(animeId, 3, "Ep 3", LocalDate.of(2026, 12, 15), false, true, null)
        );
        when(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(animeId)).thenReturn(episodes);

        Map<Integer, EpisodeVoteStats> voteStats = new LinkedHashMap<>();
        voteStats.put(1, new EpisodeVoteStats(2, new BigDecimal("10.0")));
        voteStats.put(2, new EpisodeVoteStats(6, new BigDecimal("9.0")));
        when(ratingRepositoryPort.findVoteStatsByAnime(animeId)).thenReturn(voteStats);
        when(ratingRepositoryPort.findUserScoresByAnime(viewerId, animeId)).thenReturn(Map.of(1, 9));

        AnimeEpisodesOverview overview = service.getAnimeEpisodes(animeId, viewerId, 0, 2);

        assertThat(overview.animeId()).isEqualTo(animeId);
        assertThat(overview.summary().totalEpisodes()).isEqualTo(3);
        assertThat(overview.summary().knownEpisodesCount()).isEqualTo(3);
        assertThat(overview.summary().airedEpisodesCount()).isEqualTo(3);
        assertThat(overview.summary().ratedEpisodesCount()).isEqualTo(2);
        assertThat(overview.summary().catalogDegraded()).isFalse();
        // ep1: (2*10 + 5*8)/7 = 8.57 -> highest; ep2: (6*9 + 5*8)/11 = 8.55 -> lowest
        assertThat(overview.summary().highestRatedEpisodeNumber()).isEqualTo(1);
        assertThat(overview.summary().highestRatedEpisodeScore()).isEqualByComparingTo("8.57");
        assertThat(overview.summary().lowestRatedEpisodeNumber()).isEqualTo(2);
        assertThat(overview.summary().lowestRatedEpisodeScore()).isEqualByComparingTo("8.55");

        assertThat(overview.heatmap()).hasSize(3);
        assertThat(overview.heatmap().get(0).userScore()).isEqualTo(9);
        assertThat(overview.heatmap().get(0).confidenceLabel()).isEqualTo("IN_CALIBRATION");
        assertThat(overview.heatmap().get(1).confidenceLabel()).isEqualTo("REPRESENTATIVE_SAMPLE");
        assertThat(overview.heatmap().get(1).filler()).isTrue();
        assertThat(overview.heatmap().get(2).recap()).isTrue();
        assertThat(overview.heatmap().get(2).communityScore()).isNull();
        assertThat(overview.heatmap().get(0).externalScore()).isEqualByComparingTo("8.10");

        assertThat(overview.page().page()).isZero();
        assertThat(overview.page().size()).isEqualTo(2);
        assertThat(overview.page().totalElements()).isEqualTo(3);
        assertThat(overview.page().totalPages()).isEqualTo(2);
        assertThat(overview.page().content()).hasSize(2);
        assertThat(overview.page().content().getFirst().episodeNumber()).isEqualTo(1);
        assertThat(overview.page().content().getFirst().romanjiTitle()).isEqualTo("Romaji 1");

        verify(catalogPort, never()).fetchEpisodesByMalId(any());
    }

    @Test
    void refreshesStaleFinishedAnimeFromJikanAndCompletesMissingEpisodesDeterministically() {
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.FINISHED, 3, CatalogStatus.LINKED, new ExternalIds("154587", "52991"),
                new BigDecimal("8.00"), AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.empty());
        when(catalogPort.fetchEpisodesByMalId("52991")).thenReturn(new EpisodeFetchResult(List.of(
                new ExternalEpisodeData(1, "Jikan 1", "Romaji J1", LocalDate.of(2026, 12, 1), false, false, new BigDecimal("7.00")),
                new ExternalEpisodeData(2, "Jikan 2", null, LocalDate.of(2026, 12, 8), false, false, null)
        ), false));
        List<AnimeEpisode> stored = List.of(
                episode(animeId, 1, "Jikan 1", LocalDate.of(2026, 12, 1), false, false, new BigDecimal("7.00")),
                episode(animeId, 2, "Jikan 2", LocalDate.of(2026, 12, 8), false, false, null),
                episode(animeId, 3, null, null, false, false, null)
        );
        when(episodeRepositoryPort.upsertEpisodes(eq(animeId), anyList(), eq(NOW))).thenReturn(stored);
        when(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(animeId)).thenReturn(stored);
        when(ratingRepositoryPort.findVoteStatsByAnime(animeId)).thenReturn(Map.of());

        AnimeEpisodesOverview overview = service.getAnimeEpisodes(animeId, null, 0, 25);

        verify(catalogPort).fetchEpisodesByMalId("52991");
        verify(episodeRepositoryPort).upsertEpisodes(eq(animeId), anyList(), eq(NOW));
        verify(episodeRepositoryPort).updateEpisodesSyncedAt(animeId, NOW);
        verify(ratingRepositoryPort, never()).findUserScoresByAnime(any(), any());

        assertThat(overview.summary().knownEpisodesCount()).isEqualTo(3);
        assertThat(overview.summary().catalogDegraded()).isFalse();
        assertThat(overview.summary().ratedEpisodesCount()).isZero();
        assertThat(overview.heatmap()).hasSize(3);
        assertThat(overview.page().totalElements()).isEqualTo(3);
    }

    @Test
    void marksCatalogDegradedWhenFirstSyncFailsAndUsesDeterministicFallback() {
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.AIRING, 2, CatalogStatus.LINKED, new ExternalIds("154587", "52991"),
                new BigDecimal("7.50"), AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.empty());
        when(catalogPort.fetchEpisodesByMalId("52991")).thenReturn(new EpisodeFetchResult(List.of(), true));
        List<AnimeEpisode> fallback = List.of(
                episode(animeId, 1, null, null, false, false, null),
                episode(animeId, 2, null, null, false, false, null)
        );
        when(episodeRepositoryPort.upsertEpisodes(eq(animeId), anyList(), eq(NOW))).thenReturn(fallback);
        when(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(animeId)).thenReturn(fallback);
        when(ratingRepositoryPort.findVoteStatsByAnime(animeId)).thenReturn(Map.of());

        AnimeEpisodesOverview overview = service.getAnimeEpisodes(animeId, null, 0, 25);

        assertThat(overview.summary().catalogDegraded()).isTrue();
        assertThat(overview.summary().knownEpisodesCount()).isEqualTo(2);
        assertThat(overview.heatmap().getFirst().aired()).isTrue();
        verify(episodeRepositoryPort, never()).updateEpisodesSyncedAt(any(), any());
    }

    @Test
    void coalescesConcurrentHydrationsForSameAnimeViaSingleFlightLock() throws Exception {
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.FINISHED, 2, CatalogStatus.LINKED, new ExternalIds("154587", "52991"),
                new BigDecimal("8.00"), AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));

        java.util.concurrent.atomic.AtomicReference<Instant> syncedAtRef = new java.util.concurrent.atomic.AtomicReference<>(null);
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId))
                .thenAnswer(inv -> Optional.ofNullable(syncedAtRef.get()));
        org.mockito.Mockito.doAnswer(inv -> {
            syncedAtRef.set(inv.getArgument(1));
            return null;
        }).when(episodeRepositoryPort).updateEpisodesSyncedAt(eq(animeId), any());

        java.util.concurrent.CountDownLatch enteredCatalog = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch releaseCatalog = new java.util.concurrent.CountDownLatch(1);
        when(catalogPort.fetchEpisodesByMalId("52991")).thenAnswer(inv -> {
            enteredCatalog.countDown();
            releaseCatalog.await(2, java.util.concurrent.TimeUnit.SECONDS);
            return new EpisodeFetchResult(List.of(
                    new ExternalEpisodeData(1, "Ep 1", "R1", LocalDate.of(2026, 12, 1), false, false, new BigDecimal("8.00")),
                    new ExternalEpisodeData(2, "Ep 2", "R2", LocalDate.of(2026, 12, 8), false, false, new BigDecimal("8.50"))
            ), false);
        });

        List<AnimeEpisode> stored = List.of(
                episode(animeId, 1, "Ep 1", LocalDate.of(2026, 12, 1), false, false, new BigDecimal("8.00")),
                episode(animeId, 2, "Ep 2", LocalDate.of(2026, 12, 8), false, false, new BigDecimal("8.50"))
        );
        when(episodeRepositoryPort.upsertEpisodes(eq(animeId), anyList(), eq(NOW))).thenReturn(stored);
        when(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(animeId)).thenReturn(stored);
        when(ratingRepositoryPort.findVoteStatsByAnime(animeId)).thenReturn(Map.of());

        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var firstFuture = executor.submit(() -> service.getAnimeEpisodes(animeId, null, 0, 25));
            assertThat(enteredCatalog.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            var secondFuture = executor.submit(() -> service.getAnimeEpisodes(animeId, null, 0, 25));
            Thread.sleep(40);
            releaseCatalog.countDown();

            AnimeEpisodesOverview first = firstFuture.get(3, java.util.concurrent.TimeUnit.SECONDS);
            AnimeEpisodesOverview second = secondFuture.get(3, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(first.summary().catalogDegraded()).isFalse();
            assertThat(second.summary().catalogDegraded()).isFalse();
            assertThat(second.heatmap()).hasSize(2);
        }

        verify(catalogPort, org.mockito.Mockito.times(1)).fetchEpisodesByMalId("52991");
    }

    @Test
    void catchesUnexpectedCatalogExceptionAndKeepsPreviousSyncWhenPreviouslySynced() {
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.FINISHED, 1, CatalogStatus.LINKED, new ExternalIds("154587", "52991"),
                new BigDecimal("8.00"), AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.of(NOW.minusSeconds(60L * 60 * 24 * 30)));
        when(catalogPort.fetchEpisodesByMalId("52991")).thenThrow(new IllegalStateException("Jikan down"));
        when(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(animeId)).thenReturn(List.of(
                episode(animeId, 1, "Ep 1", LocalDate.of(2026, 12, 1), false, false, null)
        ));
        when(ratingRepositoryPort.findVoteStatsByAnime(animeId)).thenReturn(Map.of());

        AnimeEpisodesOverview overview = service.getAnimeEpisodes(animeId, null, 5, 25);

        assertThat(overview.summary().catalogDegraded()).isFalse();
        assertThat(overview.page().content()).isEmpty();
        assertThat(overview.page().totalElements()).isEqualTo(1);
        verify(episodeRepositoryPort).upsertEpisodes(eq(animeId), anyList(), eq(NOW));
        verify(episodeRepositoryPort, never()).updateEpisodesSyncedAt(any(), any());
    }

    @Test
    void notYetAiredAnimeSkipsExternalCatalogAndMarksSyncedOnce() {
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.NOT_YET_AIRED, null, CatalogStatus.LINKED, new ExternalIds("999", "99999"),
                null, AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.empty());
        when(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(animeId)).thenReturn(List.of());
        when(ratingRepositoryPort.findVoteStatsByAnime(animeId)).thenReturn(Map.of());

        AnimeEpisodesOverview overview = service.getAnimeEpisodes(animeId, null, 0, 25);

        verify(catalogPort, never()).fetchEpisodesByMalId(any());
        verify(episodeRepositoryPort).updateEpisodesSyncedAt(animeId, NOW);
        assertThat(overview.heatmap()).isEmpty();
        assertThat(overview.summary().knownEpisodesCount()).isZero();
        assertThat(overview.page().totalPages()).isZero();
        assertThat(overview.summary().catalogDegraded()).isFalse();
    }

    @Test
    void unlinkedAnimeUsesDeterministicFallbackWithoutCallingExternalCatalog() {
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.FINISHED, 2, CatalogStatus.UNLINKED, new ExternalIds(null, null),
                null, AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.empty());
        List<AnimeEpisode> fallback = List.of(
                episode(animeId, 1, null, null, false, false, null),
                episode(animeId, 2, null, null, false, false, null)
        );
        when(episodeRepositoryPort.upsertEpisodes(eq(animeId), anyList(), eq(NOW))).thenReturn(fallback);
        when(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(animeId)).thenReturn(fallback);
        when(ratingRepositoryPort.findVoteStatsByAnime(animeId)).thenReturn(Map.of());

        AnimeEpisodesOverview overview = service.getAnimeEpisodes(animeId, null, 0, 10);

        verify(catalogPort, never()).fetchEpisodesByMalId(any());
        verify(episodeRepositoryPort).updateEpisodesSyncedAt(animeId, NOW);
        assertThat(overview.summary().knownEpisodesCount()).isEqualTo(2);
        assertThat(overview.summary().catalogDegraded()).isFalse();
    }

    @Test
    void unknownAnimeReturnsResourceNotFound() {
        UUID animeId = UUID.randomUUID();
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAnimeEpisodes(animeId, null, 0, 25))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ANIME_NOT_FOUND");
    }

    @Test
    void rateEpisodeUpsertsRatingAndRecalculatesCommunityScoreInRealTime() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.FINISHED, 12, CatalogStatus.LINKED, new ExternalIds("154587", "52991"),
                new BigDecimal("8.00"), AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.of(NOW.minusSeconds(600)));
        AnimeEpisode ep2 = episode(animeId, 2, "Ep 2", LocalDate.of(2026, 12, 2), false, false, new BigDecimal("9.00"));
        when(episodeRepositoryPort.findByAnimeIdAndNumber(animeId, 2)).thenReturn(Optional.of(ep2));
        when(ratingRepositoryPort.findVoteStatsForEpisode(animeId, 2)).thenReturn(new EpisodeVoteStats(1, new BigDecimal("9.0")));

        AnimeEpisodeView view = service.rateEpisode(userId, animeId, 2, 9);

        verify(ratingRepositoryPort).saveOrUpdate(userId, animeId, 2, 9, NOW);
        assertThat(view.episodeNumber()).isEqualTo(2);
        assertThat(view.userScore()).isEqualTo(9);
        assertThat(view.aired()).isTrue();
        // (1*9 + 5*8)/6 = 8.17
        assertThat(view.communityScore()).isEqualByComparingTo("8.17");
        assertThat(view.confidenceLabel()).isEqualTo("IN_CALIBRATION");
        assertThat(view.voteCount()).isEqualTo(1);
    }

    @Test
    void rateEpisodeRejectsNotYetAiredAnimeAndOutOfRangeEpisodes() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime notYetAired = anime(animeId, AiringStatus.NOT_YET_AIRED, 12, CatalogStatus.LINKED,
                new ExternalIds(null, "52991"), null, AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(notYetAired));

        assertThatThrownBy(() -> service.rateEpisode(userId, animeId, 1, 8))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "EPISODE_NOT_YET_AIRED");

        Anime finished = anime(animeId, AiringStatus.FINISHED, 12, CatalogStatus.LINKED,
                new ExternalIds(null, "52991"), null, AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(finished));

        assertThatThrownBy(() -> service.rateEpisode(userId, animeId, 13, 8))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "EPISODE_OUT_OF_RANGE");

        assertThatThrownBy(() -> service.rateEpisode(userId, animeId, 0, 8))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "EPISODE_OUT_OF_RANGE");

        assertThatThrownBy(() -> service.rateEpisode(userId, animeId, 1, 11))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_EPISODE_SCORE");

        assertThatThrownBy(() -> service.rateEpisode(userId, animeId, 1, 0))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_EPISODE_SCORE");
    }

    @Test
    void rateEpisodeRejectsExistingEpisodeThatHasNotAiredYet() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.AIRING, 12, CatalogStatus.LINKED, new ExternalIds(null, "52991"),
                null, AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.of(NOW.minusSeconds(600)));
        AnimeEpisode future = episode(animeId, 4, "Future", TODAY.plusDays(3), false, false, null);
        when(episodeRepositoryPort.findByAnimeIdAndNumber(animeId, 4)).thenReturn(Optional.of(future));

        assertThatThrownBy(() -> service.rateEpisode(userId, animeId, 4, 8))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "EPISODE_NOT_YET_AIRED");
        verify(ratingRepositoryPort, never()).saveOrUpdate(any(), any(), anyInt(), anyInt(), any());
    }

    @Test
    void rateEpisodeRejectsEpisodeBeyondAuthoritativeSyncedCatalogForAiringAnime() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.AIRING, 24, CatalogStatus.LINKED, new ExternalIds(null, "52991"),
                null, AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.of(NOW.minusSeconds(600)));
        when(episodeRepositoryPort.findByAnimeIdAndNumber(animeId, 10)).thenReturn(Optional.empty());
        when(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(animeId)).thenReturn(List.of(
                episode(animeId, 1, "Ep 1", LocalDate.of(2026, 12, 1), false, false, null),
                episode(animeId, 2, "Ep 2", LocalDate.of(2026, 12, 8), false, false, null)
        ));

        assertThatThrownBy(() -> service.rateEpisode(userId, animeId, 10, 8))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "EPISODE_NOT_YET_AIRED");
    }

    @Test
    void rateEpisodeMaterializesSlotForAiringAnimeWhenCatalogIsNotAuthoritative() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.AIRING, null, CatalogStatus.LINKED, new ExternalIds(null, "52991"),
                null, AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.empty());
        when(catalogPort.fetchEpisodesByMalId("52991")).thenReturn(new EpisodeFetchResult(List.of(), true));
        when(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(animeId)).thenReturn(List.of());
        AnimeEpisode materialized = episode(animeId, 5, null, null, false, false, null);
        when(episodeRepositoryPort.findByAnimeIdAndNumber(animeId, 5))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(materialized));
        when(episodeRepositoryPort.upsertEpisodes(eq(animeId), anyList(), eq(NOW)))
                .thenReturn(List.of(materialized));
        when(ratingRepositoryPort.findVoteStatsForEpisode(animeId, 5)).thenReturn(EpisodeVoteStats.empty());

        AnimeEpisodeView view = service.rateEpisode(userId, animeId, 5, 7);

        verify(episodeRepositoryPort, org.mockito.Mockito.atLeastOnce())
                .upsertEpisodes(eq(animeId), anyList(), eq(NOW));
        assertThat(view.episodeNumber()).isEqualTo(5);
        assertThat(view.userScore()).isEqualTo(7);
        assertThat(view.aired()).isTrue();
        assertThat(view.communityScore()).isNull();
        assertThat(view.voteCount()).isZero();
    }

    @Test
    void rateEpisodeMaterializesSlotWhenUpsertDoesNotReturnRow() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.AIRING, null, CatalogStatus.UNLINKED, new ExternalIds(null, null),
                null, AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.of(NOW.minusSeconds(60)));
        when(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(animeId)).thenReturn(List.of());
        when(episodeRepositoryPort.findByAnimeIdAndNumber(animeId, 1)).thenReturn(Optional.empty());
        when(episodeRepositoryPort.upsertEpisodes(eq(animeId), anyList(), eq(NOW))).thenReturn(List.of());
        when(ratingRepositoryPort.findVoteStatsForEpisode(animeId, 1)).thenReturn(EpisodeVoteStats.empty());

        AnimeEpisodeView view = service.rateEpisode(userId, animeId, 1, 10);

        assertThat(view.episodeNumber()).isEqualTo(1);
        assertThat(view.userScore()).isEqualTo(10);
        assertThat(view.title()).isNull();
    }

    @Test
    void deleteEpisodeRatingRemovesScoreAndRecalculatesCommunityScore() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.FINISHED, 12, CatalogStatus.LINKED, new ExternalIds(null, "52991"),
                new BigDecimal("8.00"), AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.of(NOW.minusSeconds(60)));
        AnimeEpisode ep1 = episode(animeId, 1, "Ep 1", LocalDate.of(2026, 12, 1), false, false, null);
        when(episodeRepositoryPort.findByAnimeIdAndNumber(animeId, 1)).thenReturn(Optional.of(ep1));
        when(ratingRepositoryPort.deleteByUserAndEpisode(userId, animeId, 1)).thenReturn(true);
        when(ratingRepositoryPort.findVoteStatsForEpisode(animeId, 1))
                .thenReturn(new EpisodeVoteStats(2, new BigDecimal("8.5")));

        AnimeEpisodeView view = service.deleteEpisodeRating(userId, animeId, 1);

        verify(ratingRepositoryPort).deleteByUserAndEpisode(userId, animeId, 1);
        assertThat(view.userScore()).isNull();
        assertThat(view.voteCount()).isEqualTo(2);
        // (2*8.5 + 5*8)/7 = 57/7 = 8.14
        assertThat(view.communityScore()).isEqualByComparingTo("8.14");
        assertThat(view.confidenceLabel()).isEqualTo("IN_CALIBRATION");
    }

    @Test
    void deleteEpisodeRatingThrowsNotFoundForUnknownEpisodeAndOutOfRangeNumbers() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Anime anime = anime(animeId, AiringStatus.FINISHED, 12, CatalogStatus.LINKED, new ExternalIds(null, "52991"),
                null, AmaneScoreMetric.empty());
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(anime));
        when(episodeRepositoryPort.findEpisodesSyncedAt(animeId)).thenReturn(Optional.of(NOW.minusSeconds(60)));
        when(episodeRepositoryPort.findByAnimeIdAndNumber(animeId, 99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteEpisodeRating(userId, animeId, 99))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "EPISODE_NOT_FOUND");

        assertThatThrownBy(() -> service.deleteEpisodeRating(userId, animeId, 0))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "EPISODE_OUT_OF_RANGE");
    }

    private Anime anime(
            UUID id,
            AiringStatus airingStatus,
            Integer totalEpisodes,
            CatalogStatus catalogStatus,
            ExternalIds externalIds,
            BigDecimal globalScore,
            AmaneScoreMetric metric
    ) {
        return new Anime(
                id, "Sousou no Frieren", AnimeFormat.TV, totalEpisodes, 24, airingStatus,
                AnimeSeason.FALL, 2023, LocalDate.of(2023, 9, 29), null, globalScore, catalogStatus, NOW,
                externalIds, List.of(), List.of(), List.of(), null, null, metric
        );
    }

    private AnimeEpisode episode(
            UUID animeId,
            int number,
            String title,
            LocalDate airedDate,
            boolean filler,
            boolean recap,
            BigDecimal externalScore
    ) {
        return new AnimeEpisode(
                UUID.randomUUID(), animeId, number, title, "Romaji " + number, airedDate,
                filler, recap, externalScore, NOW
        );
    }
}
