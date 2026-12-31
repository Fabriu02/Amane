package com.amane.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.UserFavoriteAnimeRepositoryPort;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FavoriteAnimeServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");

    private UserFavoriteAnimeRepositoryPort favoriteRepository;
    private AnimeRepositoryPort animeRepository;
    private FavoriteAnimeService service;

    @BeforeEach
    void setUp() {
        favoriteRepository = mock(UserFavoriteAnimeRepositoryPort.class);
        animeRepository = mock(AnimeRepositoryPort.class);
        ClockPort clockPort = () -> NOW;
        service = new FavoriteAnimeService(favoriteRepository, animeRepository, clockPort);
    }

    @Test
    void getMyFavoritesDelegatesToRepository() {
        UUID userId = UUID.randomUUID();
        Anime anime = sampleAnime(UUID.randomUUID(), "Frieren");
        when(favoriteRepository.findFavoriteAnimesByUserId(userId)).thenReturn(List.of(anime));

        assertThat(service.getMyFavorites(userId)).containsExactly(anime);
    }

    @Test
    void updateMyFavoritesReplacesOrderedFavoritesAndReturnsHydratedAnimes() {
        UUID userId = UUID.randomUUID();
        Anime first = sampleAnime(UUID.randomUUID(), "Frieren");
        Anime second = sampleAnime(UUID.randomUUID(), "Steins;Gate");
        List<UUID> orderedIds = List.of(second.id(), first.id());
        when(animeRepository.findByIds(orderedIds)).thenReturn(Map.of(first.id(), first, second.id(), second));

        List<Anime> result = service.updateMyFavorites(userId, orderedIds);

        assertThat(result).extracting(Anime::id).containsExactly(second.id(), first.id());
        verify(favoriteRepository).replaceFavorites(eq(userId), eq(orderedIds), eq(NOW));
    }

    @Test
    void updateMyFavoritesWithEmptyListClearsShowcase() {
        UUID userId = UUID.randomUUID();

        List<Anime> result = service.updateMyFavorites(userId, List.of());

        assertThat(result).isEmpty();
        verify(favoriteRepository).replaceFavorites(eq(userId), eq(List.of()), eq(NOW));
        verify(animeRepository, never()).findByIds(any());
    }

    @Test
    void updateMyFavoritesRejectsNullRequestList() {
        UUID userId = UUID.randomUUID();

        assertThatThrownBy(() -> service.updateMyFavorites(userId, null))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "INVALID_FAVORITE_LIST");
        verify(favoriteRepository, never()).replaceFavorites(any(), any(), any());
    }

    @Test
    void updateMyFavoritesRejectsMoreThanFiveAnimesWith422() {
        UUID userId = UUID.randomUUID();
        List<UUID> six = List.of(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );

        assertThatThrownBy(() -> service.updateMyFavorites(userId, six))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "FAVORITES_LIMIT_EXCEEDED");
        verify(favoriteRepository, never()).replaceFavorites(any(), any(), any());
        verify(animeRepository, never()).findByIds(any());
    }

    @Test
    void updateMyFavoritesRejectsDuplicatesAndNullEntriesWith422() {
        UUID userId = UUID.randomUUID();
        UUID duplicate = UUID.randomUUID();

        assertThatThrownBy(() -> service.updateMyFavorites(userId, List.of(duplicate, duplicate)))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "DUPLICATE_FAVORITE_ANIME");

        assertThatThrownBy(() -> service.updateMyFavorites(userId, Arrays.asList(duplicate, null)))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasFieldOrPropertyWithValue("errorCode", "DUPLICATE_FAVORITE_ANIME");

        verify(favoriteRepository, never()).replaceFavorites(any(), any(), any());
    }

    @Test
    void updateMyFavoritesThrows404WhenAnimeDoesNotExist() {
        UUID userId = UUID.randomUUID();
        UUID missingId = UUID.randomUUID();
        when(animeRepository.findByIds(List.of(missingId))).thenReturn(Map.of());

        assertThatThrownBy(() -> service.updateMyFavorites(userId, List.of(missingId)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ANIME_NOT_FOUND");
        verify(favoriteRepository, never()).replaceFavorites(any(), any(), any());
    }

    private Anime sampleAnime(UUID id, String title) {
        return new Anime(
                id, title, AnimeFormat.TV, 24, 24, AiringStatus.FINISHED,
                null, 2024, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of("Fantasy"), List.of("Madhouse"), null, null
        );
    }
}
