package com.amane.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.WatchStatus;
import com.amane.infrastructure.adapter.out.persistence.entity.AnimeEntryJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.AnimeEntryJpaRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class TrackerPersistenceAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    private AnimeEntryJpaRepository entryJpaRepository;
    private EntityManager entityManager;
    private TrackerPersistenceAdapter adapter;

    @BeforeEach
    void setUp() {
        entryJpaRepository = mock(AnimeEntryJpaRepository.class);
        entityManager = mock(EntityManager.class);
        adapter = new TrackerPersistenceAdapter(entryJpaRepository, entityManager);
    }

    @Test
    void handlesEntryCrudAndPagination() {
        UUID entryId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        AnimeEntryJpaEntity entity = new AnimeEntryJpaEntity(
                entryId, userId, animeId, WatchStatus.WATCHING, 5, 0, false, (short) 8, "Good", 1L, NOW, NOW
        );
        when(entryJpaRepository.existsByUserIdAndAnimeId(userId, animeId)).thenReturn(true);
        when(entryJpaRepository.findByUserIdAndAnimeId(userId, animeId)).thenReturn(Optional.of(entity));
        when(entryJpaRepository.saveAndFlush(any(AnimeEntryJpaEntity.class))).thenReturn(entity);
        when(entryJpaRepository.findByUserIdOrderByUpdatedAtDesc(userId, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(entity)));
        when(entryJpaRepository.findByUserIdAndStatusOrderByUpdatedAtDesc(
                userId, WatchStatus.WATCHING, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(entity)));
        when(entryJpaRepository.findAllByUserId(userId)).thenReturn(List.of(entity));

        assertThat(adapter.existsByUserIdAndAnimeId(userId, animeId)).isTrue();
        AnimeEntry loaded = adapter.findByUserIdAndAnimeId(userId, animeId).orElseThrow();
        assertThat(loaded.getVersion()).isEqualTo(1L);
        assertThat(adapter.save(loaded).getScore()).isEqualTo(8);
        assertThat(adapter.findByUserId(userId, null, 0, 20).content()).hasSize(1);
        assertThat(adapter.findByUserId(userId, WatchStatus.WATCHING, 0, 20).content()).hasSize(1);
        assertThat(adapter.findAllByUserId(userId)).hasSize(1);

        adapter.deleteByUserIdAndAnimeId(userId, animeId);
        verify(entryJpaRepository).deleteByUserIdAndAnimeId(userId, animeId);
    }

    @Test
    void filtersEntriesByGenreAndQueryThroughNativeSqlPagination() {
        UUID userId = UUID.randomUUID();
        UUID entryId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        AnimeEntryJpaEntity entity = new AnimeEntryJpaEntity(
                entryId, userId, animeId, WatchStatus.WATCHING, 5, 0, false, (short) 8, "Good", 1L, NOW, NOW
        );

        Query countQuery = mock(Query.class);
        Query idsQuery = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            return sql.startsWith("SELECT COUNT(*)") ? countQuery : idsQuery;
        });
        when(countQuery.setParameter(anyString(), any())).thenReturn(countQuery);
        when(idsQuery.setParameter(anyString(), any())).thenReturn(idsQuery);
        when(countQuery.getSingleResult()).thenReturn(2L);
        when(idsQuery.getResultList()).thenReturn(List.of(entryId));
        when(entryJpaRepository.findAllById(any())).thenReturn(List.of(entity));

        var filtered = adapter.findByUserId(userId, WatchStatus.WATCHING, "Fantasy", "Frieren", 0, 20);
        assertThat(filtered.totalElements()).isEqualTo(2L);
        assertThat(filtered.totalPages()).isEqualTo(1);
        assertThat(filtered.content()).hasSize(1);
        assertThat(filtered.content().getFirst().getAnimeId()).isEqualTo(animeId);

        var queryOnly = adapter.findByUserId(userId, null, null, "Steins;Gate", 1, 10);
        assertThat(queryOnly.totalElements()).isEqualTo(2L);
        assertThat(queryOnly.content()).hasSize(1);
    }

    @Test
    void handlesSocialLookupsAndBayesianCommunityMetricsQueries() {
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getSingleResult()).thenReturn(1L);
        when(query.getResultList()).thenReturn(List.<Object[]>of(new Object[]{animeId, 15, 3, 12, 108L}));
        when(query.executeUpdate()).thenReturn(1);

        assertThat(adapter.isBlockedInEitherDirection(u1, u2)).isTrue();
        assertThat(adapter.areAcceptedFriends(u1, u2)).isTrue();
        assertThat(adapter.findAllCommunityAggregates()).hasSize(1);

        adapter.upsertCommunityMetrics(
                animeId, 15, 3, new BigDecimal("20.00"), new BigDecimal("8.90"), 12, NOW
        );
        verify(query).executeUpdate();
    }

    @Test
    void findActiveFriendshipBetweenMapsRowAndHandlesEmptyResult() {
        UUID friendshipId = UUID.randomUUID();
        UUID requester = UUID.randomUUID();
        UUID addressee = UUID.randomUUID();
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getResultList()).thenReturn(
                List.<Object[]>of(new Object[]{friendshipId, requester, addressee, "PENDING"})
        );

        var found = adapter.findActiveFriendshipBetween(requester, addressee);
        assertThat(found).isPresent();
        assertThat(found.get().id()).isEqualTo(friendshipId);
        assertThat(found.get().requesterId()).isEqualTo(requester);
        assertThat(found.get().addresseeId()).isEqualTo(addressee);
        assertThat(found.get().status()).isEqualTo(com.amane.domain.model.FriendshipStatus.PENDING);

        when(query.getResultList()).thenReturn(List.of());
        assertThat(adapter.findActiveFriendshipBetween(requester, addressee)).isEmpty();
    }
}
