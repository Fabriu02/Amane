package com.amane.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.SeasonalSort;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase.CatalogFeedResult;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase.SeasonalFeedResult;
import com.amane.domain.port.in.catalog.SearchAnimeUseCase.AnimeSearchResult;
import com.amane.domain.port.in.catalog.SearchAnimeUseCase.SearchQuery;
import com.amane.domain.port.out.AnimeCatalogPort;
import com.amane.domain.port.out.AnimeCatalogPort.ExternalSearchPage;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.AnimeRepositoryPort.LocalSearchPage;
import com.amane.domain.port.out.ClockPort;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CatalogServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    private AnimeCatalogPort animeCatalogPort;
    private AnimeRepositoryPort animeRepositoryPort;
    private CatalogService catalogService;

    @BeforeEach
    void setUp() {
        animeCatalogPort = mock(AnimeCatalogPort.class);
        animeRepositoryPort = mock(AnimeRepositoryPort.class);
        ClockPort clockPort = () -> NOW;
        catalogService = new CatalogService(animeCatalogPort, animeRepositoryPort, clockPort);
    }

    @Test
    void searchSyncsExternalResultsAndFallsBackToLocalPgTrgmOnFailure() {
        ExternalAnimeData ext = sampleExternal("154587", "Sousou no Frieren");
        Anime synced = sampleAnime(UUID.randomUUID(), "Sousou no Frieren", AiringStatus.FINISHED, NOW);
        when(animeCatalogPort.search("Frieren", AnimeFormat.TV, null, 0, 20))
                .thenReturn(new ExternalSearchPage(List.of(ext), 1, 1));
        when(animeRepositoryPort.upsertFromExternal(ext, NOW)).thenReturn(synced);

        AnimeSearchResult ok = catalogService.search(new SearchQuery("Frieren", AnimeFormat.TV, null, 0, 20));
        assertThat(ok.catalogDegraded()).isFalse();
        assertThat(ok.content()).hasSize(1);

        // External failure -> fallback local search with catalogDegraded = true (ADR-003)
        when(animeCatalogPort.search("Steins", null, null, 0, 20))
                .thenThrow(new RuntimeException("CircuitBreaker OPEN"));
        when(animeRepositoryPort.searchLocal("Steins", null, null, 0, 20))
                .thenReturn(new LocalSearchPage(List.of(synced), 1, 1));

        AnimeSearchResult degraded = catalogService.search(new SearchQuery("Steins", null, null, 0, 20));
        assertThat(degraded.catalogDegraded()).isTrue();
        assertThat(degraded.content()).hasSize(1);
    }

    @Test
    void getByIdRefreshesStaleAnimeAndAppliesStaleIfErrorFallback() {
        UUID animeId = UUID.randomUUID();
        Anime fresh = sampleAnime(animeId, "Fresh", AiringStatus.AIRING, NOW.minus(Duration.ofHours(1)));
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(fresh));

        assertThat(catalogService.getById(animeId).canonicalTitle()).isEqualTo("Fresh");
        verify(animeCatalogPort, never()).fetchByExternalId(any());

        // Stale AIRING (>6h) refreshes externally
        Anime stale = sampleAnime(animeId, "Stale", AiringStatus.AIRING, NOW.minus(Duration.ofHours(7)));
        ExternalAnimeData refreshedExt = sampleExternal("154587", "Refreshed");
        Anime refreshed = sampleAnime(animeId, "Refreshed", AiringStatus.AIRING, NOW);
        when(animeRepositoryPort.findById(animeId)).thenReturn(Optional.of(stale));
        when(animeCatalogPort.fetchByExternalId("154587")).thenReturn(Optional.of(refreshedExt));
        when(animeRepositoryPort.upsertFromExternal(refreshedExt, NOW)).thenReturn(refreshed);

        assertThat(catalogService.getById(animeId).canonicalTitle()).isEqualTo("Refreshed");

        // Stale-if-error when external call fails
        when(animeCatalogPort.fetchByExternalId("154587")).thenThrow(new RuntimeException("AniList down"));
        assertThat(catalogService.getById(animeId).canonicalTitle()).isEqualTo("Stale");

        // Missing anime throws 404
        UUID missing = UUID.randomUUID();
        when(animeRepositoryPort.findById(missing)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> catalogService.getById(missing))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ANIME_NOT_FOUND");
    }

    @Test
    void getByIdRefreshesWhenLegacyStubOrRelatedAnimeLacksCoverImage() {
        UUID stubId = UUID.randomUUID();
        Anime legacyStub = new Anime(
                stubId, "Legacy Movie Stub", AnimeFormat.MOVIE, null, null,
                AiringStatus.FINISHED, null, null, null, null, null,
                CatalogStatus.LINKED, NOW.minus(Duration.ofHours(2)),
                new ExternalIds("16870", "16870"), List.of(), List.of(), List.of(), null, List.of()
        );
        ExternalAnimeData hydratedExt = sampleExternal("16870", "THE LAST: NARUTO THE MOVIE");
        Anime hydrated = sampleAnime(stubId, "THE LAST: NARUTO THE MOVIE", AiringStatus.FINISHED, NOW);
        when(animeRepositoryPort.findById(stubId)).thenReturn(Optional.of(legacyStub));
        when(animeCatalogPort.fetchByExternalId("16870")).thenReturn(Optional.of(hydratedExt));
        when(animeRepositoryPort.upsertFromExternal(hydratedExt, NOW)).thenReturn(hydrated);

        assertThat(catalogService.getById(stubId).canonicalTitle()).isEqualTo("THE LAST: NARUTO THE MOVIE");

        // Parent anime whose related sequel stub lacks coverImageUrl also self-heals on getById
        UUID parentId = UUID.randomUUID();
        Anime parentWithCoverlessSequel = new Anime(
                parentId, "NARUTO: Shippuuden", AnimeFormat.TV, 500, 23,
                AiringStatus.FINISHED, AnimeSeason.WINTER, 2007, null, "https://img/shippuuden.jpg",
                new BigDecimal("8.20"), CatalogStatus.LINKED, NOW.minus(Duration.ofHours(2)),
                new ExternalIds("1735", "1735"), List.of(), List.of("Action"), List.of("Pierrot"),
                null, List.of(legacyStub)
        );
        ExternalAnimeData parentExt = sampleExternal("1735", "NARUTO: Shippuuden");
        Anime refreshedParent = sampleAnime(parentId, "NARUTO: Shippuuden (Hydrated)", AiringStatus.FINISHED, NOW);
        when(animeRepositoryPort.findById(parentId)).thenReturn(Optional.of(parentWithCoverlessSequel));
        when(animeCatalogPort.fetchByExternalId("1735")).thenReturn(Optional.of(parentExt));
        when(animeRepositoryPort.upsertFromExternal(parentExt, NOW)).thenReturn(refreshedParent);

        assertThat(catalogService.getById(parentId).canonicalTitle()).isEqualTo("NARUTO: Shippuuden (Hydrated)");
    }

    @Test
    void trendingAndSeasonalReturnLiveResultsAndDegradedFallbackOnFailure() {
        ExternalAnimeData ext = sampleExternal("154587", "Frieren");
        Anime synced = sampleAnime(UUID.randomUUID(), "Frieren", AiringStatus.AIRING, NOW);
        when(animeCatalogPort.fetchTrending(20)).thenReturn(List.of(ext));
        when(animeRepositoryPort.upsertFromExternal(ext, NOW)).thenReturn(synced);

        CatalogFeedResult trending = catalogService.getTrending();
        assertThat(trending.catalogDegraded()).isFalse();
        assertThat(trending.items()).hasSize(1);

        when(animeCatalogPort.fetchTrending(20)).thenThrow(new RuntimeException("timeout"));
        when(animeRepositoryPort.findLocalTrendingFallback(20)).thenReturn(List.of(synced));
        CatalogFeedResult trendingFallback = catalogService.getTrending();
        assertThat(trendingFallback.catalogDegraded()).isTrue();
        assertThat(trendingFallback.items()).hasSize(1);

        // 2026-12-26T22:00:00Z is 2026-12-27T07:00:00+09:00 (JST) -> FALL 2026
        when(animeCatalogPort.fetchSeasonal(AnimeSeason.FALL, 2026, SeasonalSort.POPULARITY, 20))
                .thenReturn(List.of(ext));
        SeasonalFeedResult seasonal = catalogService.getSeasonal(null);
        assertThat(seasonal.season()).isEqualTo(AnimeSeason.FALL);
        assertThat(seasonal.seasonYear()).isEqualTo(2026);
        assertThat(seasonal.catalogDegraded()).isFalse();

        when(animeCatalogPort.fetchSeasonal(eq(AnimeSeason.FALL), eq(2026), eq(SeasonalSort.SCORE), eq(20)))
                .thenThrow(new RuntimeException("down"));
        when(animeRepositoryPort.findLocalSeasonalFallback(AnimeSeason.FALL, 2026, SeasonalSort.SCORE, 20))
                .thenReturn(List.of(synced));
        SeasonalFeedResult seasonalFallback = catalogService.getSeasonal(SeasonalSort.SCORE);
        assertThat(seasonalFallback.catalogDegraded()).isTrue();
    }

    @Test
    void singleCharacterSearchStaysLocalWithoutConsumingAniListQuota() {
        Anime local = sampleAnime(UUID.randomUUID(), "K-On!", AiringStatus.FINISHED, NOW);
        when(animeRepositoryPort.searchLocal("K", AnimeFormat.TV, "Fantasy", 0, 20))
                .thenReturn(new LocalSearchPage(List.of(local), 1, 1));

        AnimeSearchResult result = catalogService.search(
                new SearchQuery(" K ", AnimeFormat.TV, " Fantasy ", 0, 20)
        );

        assertThat(result.catalogDegraded()).isFalse();
        assertThat(result.content()).hasSize(1);
        assertThat(result.totalElements()).isEqualTo(1L);
        verify(animeCatalogPort, never()).search(any(), any(), any(), anyInt(), anyInt());
    }

    @Test
    void twoCharSearchWithEmptyExternalPageRescuesLocalMatches() {
        Anime local = sampleAnime(UUID.randomUUID(), "86", AiringStatus.FINISHED, NOW);
        when(animeCatalogPort.search("86", null, null, 0, 20))
                .thenReturn(new ExternalSearchPage(List.of(), 0, 0));
        when(animeRepositoryPort.searchLocal("86", null, null, 0, 20))
                .thenReturn(new LocalSearchPage(List.of(local), 1, 1));

        AnimeSearchResult result = catalogService.search(new SearchQuery("86", null, null, 0, 20));

        assertThat(result.catalogDegraded()).isFalse();
        assertThat(result.content()).hasSize(1);
        assertThat(result.content().getFirst().canonicalTitle()).isEqualTo("86");
    }

    @Test
    void suggestDelegatesToLocalRepositoryAndNeverCallsAniList() {
        Anime local = sampleAnime(UUID.randomUUID(), "Frieren", AiringStatus.FINISHED, NOW);
        when(animeRepositoryPort.suggestLocal("Fri", AnimeFormat.TV, "Fantasy", 8))
                .thenReturn(List.of(local));

        assertThat(catalogService.suggest("  Fri ", AnimeFormat.TV, " Fantasy ", 8)).hasSize(1);
        assertThat(catalogService.suggest("   ", null, null, 8)).isEmpty();
        assertThat(catalogService.suggest(null, null, null, 8)).isEmpty();
        verifyNoInteractions(animeCatalogPort);
    }

    @Test
    void listAvailableGenresMergesCanonicalAndLocalGenresDeduplicatedAndSorted() {
        when(animeRepositoryPort.findAllGenreNames())
                .thenReturn(java.util.Arrays.asList("fantasy", "Isekai", "Sci-Fi", " ", null));

        List<String> genres = catalogService.listAvailableGenres();

        assertThat(genres).contains("Action", "Fantasy", "Isekai", "Sci-Fi");
        assertThat(genres).doesNotContain("fantasy");
        assertThat(genres).isSortedAccordingTo(String.CASE_INSENSITIVE_ORDER);
        assertThat(genres.stream().map(String::toLowerCase).distinct().count()).isEqualTo(genres.size());

        when(animeRepositoryPort.findAllGenreNames()).thenReturn(null);
        assertThat(catalogService.listAvailableGenres()).hasSize(18);
    }

    private ExternalAnimeData sampleExternal(String anilistId, String title) {
        return new ExternalAnimeData(
                anilistId, "52991", title, AnimeFormat.TV, 28, 24,
                AiringStatus.FINISHED, AnimeSeason.FALL, 2023, null,
                null, new BigDecimal("9.10"), List.of(), List.of(), List.of(), List.of()
        );
    }

    private Anime sampleAnime(UUID id, String title, AiringStatus status, Instant syncedAt) {
        return new Anime(
                id, title, AnimeFormat.TV, 28, 24, status, AnimeSeason.FALL, 2023, null, null,
                new BigDecimal("9.10"), CatalogStatus.LINKED, syncedAt,
                new ExternalIds("154587", "52991"), List.of(), List.of(), List.of(), null, null
        );
    }
}
