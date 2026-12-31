package com.amane.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.port.out.AnimeRepositoryPort;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserFavoriteAnimePersistenceAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");

    private EntityManager entityManager;
    private AnimeRepositoryPort animeRepositoryPort;
    private UserFavoriteAnimePersistenceAdapter adapter;

    @BeforeEach
    void setUp() {
        entityManager = mock(EntityManager.class);
        animeRepositoryPort = mock(AnimeRepositoryPort.class);
        adapter = new UserFavoriteAnimePersistenceAdapter(entityManager, animeRepositoryPort);
    }

    @Test
    void findFavoriteAnimesHydratesAndPreservesDisplayOrder() {
        UUID userId = UUID.randomUUID();
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        Anime first = sampleAnime(firstId);
        Anime second = sampleAnime(secondId);
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter("userId", userId)).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of(secondId, firstId));
        when(animeRepositoryPort.findByIds(List.of(secondId, firstId)))
                .thenReturn(Map.of(firstId, first, secondId, second));

        List<Anime> result = adapter.findFavoriteAnimesByUserId(userId);

        assertThat(result).extracting(Anime::id).containsExactly(secondId, firstId);
    }

    @Test
    void findFavoriteAnimesReturnsEmptyWhenNoFavoritesExist() {
        UUID userId = UUID.randomUUID();
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter("userId", userId)).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of());

        assertThat(adapter.findFavoriteAnimesByUserId(userId)).isEmpty();
        verify(animeRepositoryPort, never()).findByIds(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void replaceFavoritesDeletesExistingAndInsertsOrderedRows() {
        UUID userId = UUID.randomUUID();
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), org.mockito.ArgumentMatchers.any())).thenReturn(query);
        when(query.executeUpdate()).thenReturn(1);

        adapter.replaceFavorites(userId, List.of(firstId, secondId), NOW);

        verify(query, times(3)).executeUpdate();
        verify(query).setParameter("displayOrder", (short) 1);
        verify(query).setParameter("displayOrder", (short) 2);
        verify(query).setParameter(eq("animeId"), eq(firstId));
        verify(query).setParameter(eq("animeId"), eq(secondId));
        verify(query, times(2)).setParameter(eq("addedAt"), eq(NOW));
    }

    @Test
    void replaceFavoritesWithEmptyListOnlyDeletes() {
        UUID userId = UUID.randomUUID();
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter("userId", userId)).thenReturn(query);
        when(query.executeUpdate()).thenReturn(1);

        adapter.replaceFavorites(userId, List.of(), NOW);

        verify(query, times(1)).executeUpdate();
    }

    private Anime sampleAnime(UUID id) {
        return new Anime(
                id, "Frieren", AnimeFormat.TV, 28, 24, AiringStatus.FINISHED,
                null, 2023, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of("Fantasy"), List.of("Madhouse"), null, null
        );
    }
}
