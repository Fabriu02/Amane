package com.amane.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.AnimeTitle;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.SeasonalSort;
import com.amane.domain.model.TitleType;
import com.amane.domain.port.out.AnimeRepositoryPort.LocalSearchPage;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.infrastructure.adapter.out.persistence.entity.AnimeExternalIdJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.entity.AnimeJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.AnimeExternalIdJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.AnimeJpaRepository;
import com.amane.infrastructure.adapter.out.persistence.repository.AnimeMetricsJpaRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AnimePersistenceAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    private AnimeJpaRepository animeJpaRepository;
    private AnimeExternalIdJpaRepository externalIdJpaRepository;
    private AnimeMetricsJpaRepository metricsJpaRepository;
    private IdGeneratorPort idGeneratorPort;
    private EntityManager entityManager;
    private AnimePersistenceAdapter adapter;

    @BeforeEach
    void setUp() {
        animeJpaRepository = mock(AnimeJpaRepository.class);
        externalIdJpaRepository = mock(AnimeExternalIdJpaRepository.class);
        metricsJpaRepository = mock(AnimeMetricsJpaRepository.class);
        idGeneratorPort = UUID::randomUUID;
        entityManager = mock(EntityManager.class);
        adapter = new AnimePersistenceAdapter(
                animeJpaRepository,
                externalIdJpaRepository,
                metricsJpaRepository,
                idGeneratorPort,
                entityManager
        );
    }

    @Test
    void upsertFromExternalResolvesDualIdentityAndHydratesDetails() {
        UUID existingId = UUID.randomUUID();
        when(externalIdJpaRepository.findByProviderAndExternalId("ANILIST", "154587"))
                .thenReturn(Optional.empty());
        when(externalIdJpaRepository.findByProviderAndExternalId("MAL", "52991"))
                .thenReturn(Optional.of(new AnimeExternalIdJpaEntity(
                        UUID.randomUUID(), existingId, "MAL", "52991", NOW
                )));
        when(externalIdJpaRepository.findByAnimeId(existingId)).thenReturn(List.of(
                new AnimeExternalIdJpaEntity(UUID.randomUUID(), existingId, "ANILIST", "154587", NOW),
                new AnimeExternalIdJpaEntity(UUID.randomUUID(), existingId, "MAL", "52991", NOW)
        ));
        when(metricsJpaRepository.findById(existingId)).thenReturn(Optional.empty());

        Query nativeQuery = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(nativeQuery);
        when(nativeQuery.setParameter(anyString(), any())).thenReturn(nativeQuery);
        when(nativeQuery.executeUpdate()).thenReturn(1);
        when(nativeQuery.getResultList()).thenReturn(List.of());

        ExternalAnimeData ext = new ExternalAnimeData(
                "154587", "52991", "Sousou no Frieren", AnimeFormat.TV, 28, 24,
                AiringStatus.FINISHED, AnimeSeason.FALL, 2023, LocalDate.of(2023, 9, 29),
                "https://img/frieren.jpg", new BigDecimal("9.10"),
                List.of(new AnimeTitle("Sousou no Frieren", TitleType.ROMAJI, "ja-Latn")),
                List.of("Adventure"), List.of("Madhouse"), List.of()
        );

        Anime saved = adapter.upsertFromExternal(ext, NOW);

        assertThat(saved.id()).isEqualTo(existingId);
        assertThat(saved.externalIds().anilistId()).isEqualTo("154587");
        assertThat(saved.externalIds().malId()).isEqualTo("52991");
        assertThat(saved.canonicalTitle()).isEqualTo("Sousou no Frieren");
    }

    @Test
    void localSearchTrendingSeasonalAndStaleQueriesHydrateAnimes() {
        UUID animeId = UUID.randomUUID();
        AnimeJpaEntity entity = new AnimeJpaEntity(
                animeId, "Steins;Gate", AnimeFormat.TV, 24, 24, AiringStatus.FINISHED,
                AnimeSeason.SPRING, (short) 2011, null, null, new BigDecimal("8.90"),
                CatalogStatus.LINKED, NOW
        );
        when(animeJpaRepository.findById(animeId)).thenReturn(Optional.of(entity));
        when(externalIdJpaRepository.findByAnimeId(animeId)).thenReturn(List.of());

        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getSingleResult()).thenReturn(1L);
        when(query.getResultList()).thenReturn(List.of(animeId));

        LocalSearchPage page = adapter.searchLocal("Steins", AnimeFormat.TV, "Sci-Fi", 0, 20);
        assertThat(page.totalElements()).isEqualTo(1L);
        assertThat(page.content()).hasSize(1);

        assertThat(adapter.findLocalTrendingFallback(20)).hasSize(1);
        assertThat(adapter.findLocalSeasonalFallback(AnimeSeason.SPRING, 2011, SeasonalSort.SCORE, 20)).hasSize(1);
        assertThat(adapter.findTrackedStaleAnimes(AiringStatus.AIRING, NOW, 10)).hasSize(1);
        assertThat(adapter.findCommunityTop(AnimeFormat.TV, 20)).hasSize(1);
    }
}
