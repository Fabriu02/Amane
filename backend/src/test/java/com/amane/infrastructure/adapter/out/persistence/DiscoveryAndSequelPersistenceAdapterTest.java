package com.amane.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.RelationType;
import com.amane.domain.model.SequelAlertStage;
import com.amane.domain.port.out.AnimeRepositoryPort;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DiscoveryAndSequelPersistenceAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    @Test
    void executesTrackedRatedCandidateSequelAndDeliveryQueries() {
        EntityManager em = mock(EntityManager.class);
        AnimeRepositoryPort animeRepo = mock(AnimeRepositoryPort.class);
        Query query = mock(Query.class);
        when(em.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);

        UUID userId = UUID.randomUUID();
        UUID animeId = UUID.randomUUID();
        UUID sequelId = UUID.randomUUID();
        Anime anime = new Anime(
                animeId, "Frieren", AnimeFormat.TV, 28, 24, AiringStatus.FINISHED,
                null, null, null, null, null, CatalogStatus.LINKED, NOW,
                null, List.of(), List.of("Fantasy"), List.of("Madhouse"), null, null
        );
        when(animeRepo.findById(animeId)).thenReturn(Optional.of(anime));

        DiscoveryAndSequelPersistenceAdapter adapter = new DiscoveryAndSequelPersistenceAdapter(em, animeRepo);

        when(query.getResultList()).thenReturn(List.of(animeId));
        assertThat(adapter.findAllTrackedAnimeIds(userId)).containsExactly(animeId);
        assertThat(adapter.findCandidateAnimesNotInUserList(userId, 50)).hasSize(1);

        when(query.getResultList()).thenReturn(List.<Object[]>of(new Object[]{animeId, 9}));
        assertThat(adapter.findRatedAnimesByUserId(userId)).hasSize(1);

        when(query.getSingleResult()).thenReturn(1L);
        when(query.getResultList()).thenReturn(List.<Object[]>of(new Object[]{animeId, sequelId, "SEQUEL"}));
        var page = adapter.findSequelRelationsForUser(userId, 0, 20);
        assertThat(page.totalElements()).isEqualTo(1L);
        assertThat(page.content().getFirst().relationType()).isEqualTo(RelationType.SEQUEL);

        when(query.getResultList()).thenReturn(List.<Object[]>of(
                new Object[]{userId, animeId, "Frieren", sequelId, "Frieren S2", "AIRING", "AIRING"}
        ));
        assertThat(adapter.findUndeliveredAlerts(10)).hasSize(1);

        when(query.executeUpdate()).thenReturn(1);
        assertThat(adapter.markAlertDelivered(userId, sequelId, SequelAlertStage.AIRING, NOW)).isTrue();
    }
}
