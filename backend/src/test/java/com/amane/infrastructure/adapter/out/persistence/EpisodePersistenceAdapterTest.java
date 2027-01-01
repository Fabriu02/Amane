package com.amane.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.model.AnimeEpisode;
import com.amane.domain.model.AnimeEpisodeRating;
import com.amane.domain.model.ExternalEpisodeData;
import com.amane.domain.port.out.AnimeEpisodeRatingRepositoryPort.EpisodeVoteStats;
import com.amane.domain.port.out.IdGeneratorPort;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for EpisodePersistenceAdapter native queries, row hydration and upsert semantics
 * (T-040/T-041, ADR-012).
 */
class EpisodePersistenceAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    private EntityManager entityManager;
    private Query query;
    private IdGeneratorPort idGeneratorPort;
    private EpisodePersistenceAdapter adapter;

    @BeforeEach
    void setUp() {
        entityManager = mock(EntityManager.class);
        query = mock(Query.class);
        idGeneratorPort = mock(IdGeneratorPort.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.executeUpdate()).thenReturn(1);
        when(idGeneratorPort.nextId()).thenReturn(UUID.randomUUID());
        adapter = new EpisodePersistenceAdapter(entityManager, idGeneratorPort);
    }

    @Test
    void readsAndUpdatesEpisodesSyncedAt() {
        when(query.getResultList()).thenReturn(List.of(Timestamp.from(NOW)));
        assertThat(adapter.findEpisodesSyncedAt(UUID.randomUUID())).contains(NOW);

        when(query.getResultList()).thenReturn(List.of(Instant.parse("2026-01-01T00:00:00Z")));
        assertThat(adapter.findEpisodesSyncedAt(UUID.randomUUID()))
                .contains(Instant.parse("2026-01-01T00:00:00Z"));

        when(query.getResultList()).thenReturn(List.of());
        assertThat(adapter.findEpisodesSyncedAt(UUID.randomUUID())).isEmpty();

        when(query.getResultList()).thenReturn(Arrays.asList((Object) null));
        assertThat(adapter.findEpisodesSyncedAt(UUID.randomUUID())).isEmpty();

        adapter.updateEpisodesSyncedAt(UUID.randomUUID(), NOW);
        verify(query, times(1)).executeUpdate();
    }

    @Test
    void hydratesEpisodeRowsFromNativeQuery() {
        UUID animeId = UUID.randomUUID();
        UUID episodeId = UUID.randomUUID();
        LocalDate aired = LocalDate.of(2026, 12, 1);
        when(query.getResultList()).thenReturn(List.<Object[]>of(new Object[]{
                episodeId, animeId, 3, "Ep 3", "Romaji 3", java.sql.Date.valueOf(aired),
                true, false, new BigDecimal("8.50"), Timestamp.from(NOW)
        }));

        List<AnimeEpisode> episodes = adapter.findAllByAnimeIdOrderByNumber(animeId);

        assertThat(episodes).hasSize(1);
        AnimeEpisode episode = episodes.getFirst();
        assertThat(episode.id()).isEqualTo(episodeId);
        assertThat(episode.animeId()).isEqualTo(animeId);
        assertThat(episode.episodeNumber()).isEqualTo(3);
        assertThat(episode.title()).isEqualTo("Ep 3");
        assertThat(episode.romanjiTitle()).isEqualTo("Romaji 3");
        assertThat(episode.airedDate()).isEqualTo(aired);
        assertThat(episode.filler()).isTrue();
        assertThat(episode.recap()).isFalse();
        assertThat(episode.externalScore()).isEqualByComparingTo("8.50");
        assertThat(episode.syncedAt()).isEqualTo(NOW);
    }

    @Test
    void hydratesEpisodesWithNullNullableColumnsAndEmptyResult() {
        UUID animeId = UUID.randomUUID();
        when(query.getResultList()).thenReturn(List.<Object[]>of(new Object[]{
                UUID.randomUUID(), animeId, 1, null, null, null,
                false, true, null, null
        }));
        AnimeEpisode episode = adapter.findAllByAnimeIdOrderByNumber(animeId).getFirst();
        assertThat(episode.title()).isNull();
        assertThat(episode.airedDate()).isNull();
        assertThat(episode.externalScore()).isNull();
        assertThat(episode.recap()).isTrue();
        assertThat(episode.syncedAt()).isNull();

        when(query.getResultList()).thenReturn(List.of());
        assertThat(adapter.findAllByAnimeIdOrderByNumber(animeId)).isEmpty();
    }

    @Test
    void findsSingleEpisodeByAnimeAndNumber() {
        UUID animeId = UUID.randomUUID();
        LocalDate aired = LocalDate.of(2026, 12, 2);
        when(query.getResultList()).thenReturn(List.<Object[]>of(new Object[]{
                UUID.randomUUID(), animeId, 2, "Ep 2", null, aired.toString(),
                false, false, null, Instant.parse("2026-12-02T00:00:00Z").toString()
        }));

        Optional<AnimeEpisode> found = adapter.findByAnimeIdAndNumber(animeId, 2);
        assertThat(found).isPresent();
        assertThat(found.get().airedDate()).isEqualTo(aired);

        when(query.getResultList()).thenReturn(List.of());
        assertThat(adapter.findByAnimeIdAndNumber(animeId, 9)).isEmpty();
    }

    @Test
    void upsertsEpisodesWithoutDeletingAndSkipsInvalidEntries() {
        UUID animeId = UUID.randomUUID();
        when(query.getResultList()).thenReturn(List.<Object[]>of(new Object[]{
                UUID.randomUUID(), animeId, 1, "A".repeat(320), "Romaji", LocalDate.of(2026, 12, 1),
                false, false, new BigDecimal("7.00"), Timestamp.from(NOW)
        }));

        List<AnimeEpisode> stored = adapter.upsertEpisodes(animeId, Arrays.asList(
                null,
                new ExternalEpisodeData(0, "ignored", null, null, false, false, null),
                new ExternalEpisodeData(1, "A".repeat(320), "Romaji", LocalDate.of(2026, 12, 1), false, false, new BigDecimal("7.00"))
        ), NOW);

        assertThat(stored).hasSize(1);
        verify(query, times(1)).executeUpdate();
        org.mockito.ArgumentCaptor<String> sqlCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(entityManager, org.mockito.Mockito.atLeastOnce()).createNativeQuery(sqlCaptor.capture());
        assertThat(sqlCaptor.getAllValues())
                .anySatisfy(sql -> assertThat(sql)
                        .contains("COALESCE(EXCLUDED.title, anime_episodes.title)")
                        .contains("COALESCE(EXCLUDED.external_score, anime_episodes.external_score)"));
        adapter.upsertEpisodes(animeId, null, NOW);
        verify(query, times(1)).executeUpdate();
    }

    @Test
    void savesUpdatesAndDeletesEpisodeRatings() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        UUID ratingId = UUID.randomUUID();
        when(query.getResultList()).thenReturn(List.<Object[]>of(new Object[]{
                ratingId, Timestamp.from(NOW), Timestamp.from(NOW.plusSeconds(30))
        }));

        AnimeEpisodeRating saved = adapter.saveOrUpdate(userId, animeId, 2, 9, NOW);
        assertThat(saved.id()).isEqualTo(ratingId);
        assertThat(saved.score()).isEqualTo(9);
        assertThat(saved.updatedAt()).isEqualTo(NOW.plusSeconds(30));

        when(query.getResultList()).thenReturn(List.of());
        AnimeEpisodeRating fallback = adapter.saveOrUpdate(userId, animeId, 3, 7, NOW);
        assertThat(fallback.id()).isNotNull();
        assertThat(fallback.episodeNumber()).isEqualTo(3);

        when(query.executeUpdate()).thenReturn(1, 0);
        assertThat(adapter.deleteByUserAndEpisode(userId, animeId, 2)).isTrue();
        assertThat(adapter.deleteByUserAndEpisode(userId, animeId, 2)).isFalse();
    }

    @Test
    void queriesUserScoresAndVoteAggregates() {
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        when(query.getResultList()).thenReturn(List.<Object[]>of(
                new Object[]{1, 8},
                new Object[]{2, 9}
        ));
        Map<Integer, Integer> scores = adapter.findUserScoresByAnime(userId, animeId);
        assertThat(scores).containsEntry(1, 8).containsEntry(2, 9);

        when(query.getResultList()).thenReturn(List.of(9));
        assertThat(adapter.findUserScore(userId, animeId, 2)).contains(9);
        when(query.getResultList()).thenReturn(List.of());
        assertThat(adapter.findUserScore(userId, animeId, 2)).isEmpty();

        when(query.getResultList()).thenReturn(List.<Object[]>of(
                new Object[]{1, 2L, new BigDecimal("8.50")}
        ));
        Map<Integer, EpisodeVoteStats> stats = adapter.findVoteStatsByAnime(animeId);
        assertThat(stats).containsKey(1);
        assertThat(stats.get(1).voteCount()).isEqualTo(2L);
        assertThat(stats.get(1).averageScore()).isEqualByComparingTo("8.50");

        when(query.getResultList()).thenReturn(List.<Object[]>of(new Object[]{3L, new BigDecimal("9.00")}));
        EpisodeVoteStats single = adapter.findVoteStatsForEpisode(animeId, 1);
        assertThat(single.voteCount()).isEqualTo(3L);
        assertThat(single.averageScore()).isEqualByComparingTo("9.00");

        when(query.getResultList()).thenReturn(List.<Object[]>of(new Object[]{0L, null}));
        assertThat(adapter.findVoteStatsForEpisode(animeId, 1)).isEqualTo(EpisodeVoteStats.empty());

        when(query.getResultList()).thenReturn(List.of());
        assertThat(adapter.findVoteStatsForEpisode(animeId, 1)).isEqualTo(EpisodeVoteStats.empty());
    }
}
