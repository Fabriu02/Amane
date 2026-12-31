package com.amane.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.AnimeTitle;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.ExternalAnimeData.ExternalAnimeRelation;
import com.amane.domain.model.RelationType;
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
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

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

    @Test
    void suggestLocalAndFindAllGenreNamesFilterNativeRowsAndHydrateGenresInSummaries() {
        UUID animeId = UUID.randomUUID();
        AnimeJpaEntity entity = new AnimeJpaEntity(
                animeId, "Steins;Gate", AnimeFormat.TV, 24, 24, AiringStatus.FINISHED,
                AnimeSeason.SPRING, (short) 2011, null, null, new BigDecimal("8.90"),
                CatalogStatus.LINKED, NOW
        );
        when(animeJpaRepository.findById(animeId)).thenReturn(Optional.of(entity));
        when(externalIdJpaRepository.findByAnimeId(animeId)).thenReturn(List.of());
        when(metricsJpaRepository.findById(animeId)).thenReturn(Optional.empty());

        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            Query q = mock(Query.class);
            when(q.setParameter(anyString(), any())).thenReturn(q);
            if (sql.startsWith("SELECT COUNT(*)")) {
                when(q.getSingleResult()).thenReturn(1L);
            } else if (sql.contains("JOIN anime_genres")) {
                when(q.getResultList()).thenReturn(List.of("Action", "Fantasy"));
            } else if (sql.contains("FROM genres g") && sql.contains("ORDER BY g.name ASC")) {
                when(q.getResultList()).thenReturn(List.of("Action", "Sci-Fi", 42));
            } else if (sql.contains("FROM animes a")) {
                when(q.getResultList()).thenReturn(List.of(animeId));
            } else {
                when(q.getResultList()).thenReturn(List.of());
            }
            return q;
        });

        LocalSearchPage page = adapter.searchLocal("Steins", AnimeFormat.TV, "Sci-Fi", 0, 20);
        assertThat(page.totalElements()).isEqualTo(1L);
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().getFirst().genres()).containsExactly("Action", "Fantasy");

        List<Anime> suggestions = adapter.suggestLocal("Steins;Gate", AnimeFormat.TV, null, 5);
        assertThat(suggestions).hasSize(1);
        assertThat(suggestions.getFirst().genres()).containsExactly("Action", "Fantasy");

        assertThat(adapter.findAllGenreNames()).containsExactly("Action", "Sci-Fi");
    }

    @Test
    void findByIdsBatchHydratesAnimesWithExternalIdsTitlesGenresAndStudios() {
        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();
        AnimeJpaEntity e1 = new AnimeJpaEntity(
                id1, "Frieren", AnimeFormat.TV, 28, 24, AiringStatus.FINISHED,
                AnimeSeason.FALL, (short) 2023, null, null, new BigDecimal("9.10"),
                CatalogStatus.LINKED, NOW
        );
        AnimeJpaEntity e2 = new AnimeJpaEntity(
                id2, "Steins;Gate", AnimeFormat.TV, 24, 24, AiringStatus.FINISHED,
                AnimeSeason.SPRING, (short) 2011, null, null, new BigDecimal("9.00"),
                CatalogStatus.LINKED, NOW
        );
        when(animeJpaRepository.findAllById(any())).thenReturn(List.of(e1, e2));
        when(externalIdJpaRepository.findByAnimeIdIn(List.of(id1, id2))).thenReturn(List.of(
                new AnimeExternalIdJpaEntity(UUID.randomUUID(), id1, "ANILIST", "154587", NOW),
                new AnimeExternalIdJpaEntity(UUID.randomUUID(), id1, "MAL", "52991", NOW)
        ));
        when(metricsJpaRepository.findAllById(any())).thenReturn(List.of());

        Query titlesQuery = mock(Query.class);
        Query genresQuery = mock(Query.class);
        Query studiosQuery = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            if (sql.contains("FROM anime_titles")) {
                return titlesQuery;
            }
            if (sql.contains("FROM genres g")) {
                return genresQuery;
            }
            return studiosQuery;
        });
        when(titlesQuery.setParameter(anyString(), any())).thenReturn(titlesQuery);
        when(genresQuery.setParameter(anyString(), any())).thenReturn(genresQuery);
        when(studiosQuery.setParameter(anyString(), any())).thenReturn(studiosQuery);
        when(titlesQuery.getResultList()).thenReturn(List.<Object[]>of(
                new Object[]{id1, "Sousou no Frieren", "NATIVE", "ja"}
        ));
        when(genresQuery.getResultList()).thenReturn(List.<Object[]>of(
                new Object[]{id1, "Fantasy"},
                new Object[]{id1, "Adventure"},
                new Object[]{id2, "Sci-Fi"}
        ));
        when(studiosQuery.getResultList()).thenReturn(List.<Object[]>of(
                new Object[]{id1, "Madhouse"}
        ));

        Map<UUID, Anime> result = adapter.findByIds(List.of(id1, id2, id1));

        assertThat(result).containsOnlyKeys(id1, id2);
        Anime first = result.get(id1);
        assertThat(first.canonicalTitle()).isEqualTo("Frieren");
        assertThat(first.externalIds().anilistId()).isEqualTo("154587");
        assertThat(first.externalIds().malId()).isEqualTo("52991");
        assertThat(first.genres()).containsExactly("Fantasy", "Adventure");
        assertThat(first.studios()).containsExactly("Madhouse");
        assertThat(first.titles()).hasSize(1);
        assertThat(first.titles().getFirst().type()).isEqualTo(TitleType.NATIVE);
        Anime second = result.get(id2);
        assertThat(second.externalIds().anilistId()).isNull();
        assertThat(second.externalIds().malId()).isNull();
        assertThat(second.genres()).containsExactly("Sci-Fi");
    }

    @Test
    void findByIdsReturnsEmptyForNullOrEmptyInputAndMissingIds() {
        assertThat(adapter.findByIds(null)).isEmpty();
        assertThat(adapter.findByIds(java.util.List.of())).isEmpty();
        when(animeJpaRepository.findAllById(any())).thenReturn(List.of());
        assertThat(adapter.findByIds(java.util.List.of(UUID.randomUUID()))).isEmpty();
    }

    @Test
    void upsertRelationsCreatesHydratedCoverStubsAndBackfillsLegacyStubs() {
        UUID sourceId = UUID.randomUUID();
        UUID legacyStubId = UUID.randomUUID();

        when(externalIdJpaRepository.findByProviderAndExternalId("ANILIST", "1735"))
                .thenReturn(Optional.of(new AnimeExternalIdJpaEntity(
                        UUID.randomUUID(), sourceId, "ANILIST", "1735", NOW
                )));
        when(externalIdJpaRepository.findByProviderAndExternalId("ANILIST", "20"))
                .thenReturn(Optional.empty());
        when(externalIdJpaRepository.findByProviderAndExternalId("MAL", "20"))
                .thenReturn(Optional.empty());
        when(externalIdJpaRepository.findByProviderAndExternalId("ANILIST", "16870"))
                .thenReturn(Optional.of(new AnimeExternalIdJpaEntity(
                        UUID.randomUUID(), legacyStubId, "ANILIST", "16870", NOW
                )));

        AnimeJpaEntity legacyStub = new AnimeJpaEntity(
                legacyStubId, "THE LAST: NARUTO THE MOVIE", AnimeFormat.MOVIE, null, null,
                AiringStatus.FINISHED, null, null, null, null, null, CatalogStatus.LINKED, NOW
        );
        when(animeJpaRepository.findById(any())).thenAnswer(inv -> {
            UUID id = inv.getArgument(0);
            return legacyStubId.equals(id) ? Optional.of(legacyStub) : Optional.empty();
        });
        when(externalIdJpaRepository.findByAnimeId(any())).thenReturn(List.of());
        when(metricsJpaRepository.findById(any())).thenReturn(Optional.empty());

        Query nativeQuery = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(nativeQuery);
        when(nativeQuery.setParameter(anyString(), any())).thenReturn(nativeQuery);
        when(nativeQuery.executeUpdate()).thenReturn(1);
        when(nativeQuery.getResultList()).thenReturn(List.of());

        ExternalAnimeRelation newPrequel = new ExternalAnimeRelation(
                "20", "20", "NARUTO", AnimeFormat.TV, 220, AiringStatus.FINISHED,
                AnimeSeason.FALL, 2002, "https://img/naruto.jpg", new BigDecimal("7.90"),
                List.of(new AnimeTitle("NARUTO", TitleType.ROMAJI, "ja-Latn")),
                RelationType.PREQUEL
        );
        ExternalAnimeRelation existingSideStory = new ExternalAnimeRelation(
                "16870", "16870", "THE LAST: NARUTO THE MOVIE", AnimeFormat.MOVIE, 1,
                AiringStatus.FINISHED, AnimeSeason.FALL, 2014, "https://img/the-last.jpg",
                new BigDecimal("7.80"),
                List.of(new AnimeTitle("THE LAST: NARUTO THE MOVIE", TitleType.ROMAJI, "ja-Latn")),
                RelationType.SIDE_STORY
        );

        ExternalAnimeData shippuuden = new ExternalAnimeData(
                "1735", "1735", "NARUTO: Shippuuden", AnimeFormat.TV, 500, 23,
                AiringStatus.FINISHED, AnimeSeason.WINTER, 2007, LocalDate.of(2007, 2, 15),
                "https://img/shippuuden.jpg", new BigDecimal("8.20"),
                List.of(new AnimeTitle("NARUTO: Shippuuden", TitleType.ROMAJI, "ja-Latn")),
                List.of("Action"), List.of("Pierrot"),
                List.of(newPrequel, existingSideStory)
        );

        adapter.upsertFromExternal(shippuuden, NOW);

        ArgumentCaptor<AnimeJpaEntity> savedCaptor = ArgumentCaptor.forClass(AnimeJpaEntity.class);
        verify(animeJpaRepository, atLeastOnce()).save(savedCaptor.capture());

        List<AnimeJpaEntity> savedEntities = savedCaptor.getAllValues();
        assertThat(savedEntities).hasSize(3);

        AnimeJpaEntity savedPrequelStub = savedEntities.get(1);
        assertThat(savedPrequelStub.getCanonicalTitle()).isEqualTo("NARUTO");
        assertThat(savedPrequelStub.getCoverImageUrl()).isEqualTo("https://img/naruto.jpg");
        assertThat(savedPrequelStub.getTotalEpisodes()).isEqualTo(220);
        assertThat(savedPrequelStub.getLastSyncedAt()).isEqualTo(Instant.EPOCH);

        AnimeJpaEntity backfilledMovie = savedEntities.get(2);
        assertThat(backfilledMovie.getId()).isEqualTo(legacyStubId);
        assertThat(backfilledMovie.getCoverImageUrl()).isEqualTo("https://img/the-last.jpg");
        assertThat(backfilledMovie.getTotalEpisodes()).isEqualTo(1);
        assertThat(backfilledMovie.getSeasonYear()).isEqualTo((short) 2014);
        assertThat(backfilledMovie.getLastSyncedAt()).isEqualTo(Instant.EPOCH);
    }

    @Test
    void findByExternalIdsReturnsEmptyForEmptyInputAndHydratesMatchedLinks() {
        assertThat(adapter.findByExternalIds("MAL", null)).isEmpty();
        assertThat(adapter.findByExternalIds("MAL", List.of())).isEmpty();
        verify(externalIdJpaRepository, never()).findByProviderAndExternalIdIn(anyString(), any());

        when(externalIdJpaRepository.findByProviderAndExternalIdIn("MAL", List.of("99"))).thenReturn(List.of());
        assertThat(adapter.findByExternalIds("MAL", List.of("99"))).isEmpty();

        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();
        AnimeJpaEntity e1 = new AnimeJpaEntity(
                id1, "Anime One", AnimeFormat.TV, 12, 24, AiringStatus.FINISHED,
                null, null, null, null, null, CatalogStatus.LINKED, NOW
        );
        AnimeJpaEntity e2 = new AnimeJpaEntity(
                id2, "Anime Two", AnimeFormat.MOVIE, 1, 90, AiringStatus.FINISHED,
                null, null, null, null, null, CatalogStatus.UNLINKED, NOW
        );
        when(externalIdJpaRepository.findByProviderAndExternalIdIn("MAL", List.of("11", "22")))
                .thenReturn(List.of(
                        new AnimeExternalIdJpaEntity(UUID.randomUUID(), id1, "MAL", "11", NOW),
                        new AnimeExternalIdJpaEntity(UUID.randomUUID(), id2, "MAL", "22", NOW)
                ));
        when(animeJpaRepository.findAllById(any())).thenReturn(List.of(e1, e2));
        when(externalIdJpaRepository.findByAnimeId(id1))
                .thenReturn(List.of(new AnimeExternalIdJpaEntity(UUID.randomUUID(), id1, "MAL", "11", NOW)));
        when(externalIdJpaRepository.findByAnimeId(id2))
                .thenReturn(List.of(new AnimeExternalIdJpaEntity(UUID.randomUUID(), id2, "MAL", "22", NOW)));
        when(metricsJpaRepository.findById(any())).thenReturn(Optional.empty());

        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of());

        Map<String, Anime> result = adapter.findByExternalIds("MAL", List.of("11", "22"));

        assertThat(result).containsOnlyKeys("11", "22");
        assertThat(result.get("11").canonicalTitle()).isEqualTo("Anime One");
        assertThat(result.get("11").externalIds().malId()).isEqualTo("11");
        assertThat(result.get("22").catalogStatus()).isEqualTo(CatalogStatus.UNLINKED);
        assertThat(result.get("22").externalIds().malId()).isEqualTo("22");
    }

    @Test
    void createUnlinkedMalStubReusesExistingMalLinkAndPersistsNewUnlinkedStub() {
        UUID existingId = UUID.randomUUID();
        AnimeJpaEntity existing = new AnimeJpaEntity(
                existingId, "Already There", AnimeFormat.TV, 12, 24, AiringStatus.FINISHED,
                null, null, null, null, null, CatalogStatus.LINKED, NOW
        );
        when(externalIdJpaRepository.findByProviderAndExternalId("MAL", "500"))
                .thenReturn(Optional.of(new AnimeExternalIdJpaEntity(
                        UUID.randomUUID(), existingId, "MAL", "500", NOW
                )));
        when(animeJpaRepository.findById(existingId)).thenReturn(Optional.of(existing));
        when(externalIdJpaRepository.findByAnimeId(existingId))
                .thenReturn(List.of(new AnimeExternalIdJpaEntity(UUID.randomUUID(), existingId, "MAL", "500", NOW)));
        when(metricsJpaRepository.findById(existingId)).thenReturn(Optional.empty());

        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of());

        Anime reused = adapter.createUnlinkedMalStub(
                "500", "Ignored", AnimeFormat.MOVIE, 1, AiringStatus.FINISHED, NOW
        );
        assertThat(reused.id()).isEqualTo(existingId);
        assertThat(reused.canonicalTitle()).isEqualTo("Already There");
        verify(animeJpaRepository, never()).save(any());

        when(externalIdJpaRepository.findByProviderAndExternalId("MAL", "999")).thenReturn(Optional.empty());
        when(externalIdJpaRepository.findByAnimeId(any())).thenReturn(List.of());
        when(metricsJpaRepository.findById(any())).thenReturn(Optional.empty());

        Anime stub = adapter.createUnlinkedMalStub(
                "999", "  Brand New Stub  ", AnimeFormat.MOVIE, 1, AiringStatus.FINISHED, NOW
        );

        assertThat(stub.catalogStatus()).isEqualTo(CatalogStatus.UNLINKED);
        assertThat(stub.canonicalTitle()).isEqualTo("Brand New Stub");
        assertThat(stub.totalEpisodes()).isEqualTo(1);
        ArgumentCaptor<AnimeJpaEntity> savedCaptor = ArgumentCaptor.forClass(AnimeJpaEntity.class);
        verify(animeJpaRepository).save(savedCaptor.capture());
        AnimeJpaEntity saved = savedCaptor.getValue();
        assertThat(saved.getCatalogStatus()).isEqualTo(CatalogStatus.UNLINKED);
        assertThat(saved.getCanonicalTitle()).isEqualTo("Brand New Stub");
        assertThat(saved.getLastSyncedAt()).isEqualTo(NOW);
        // At least one native insert for the MAL external id and one for the ROMAJI title
        verify(entityManager, atLeast(2)).createNativeQuery(anyString());
    }
}
