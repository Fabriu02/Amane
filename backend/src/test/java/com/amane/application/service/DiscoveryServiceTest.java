package com.amane.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ExplanationLanguage;
import com.amane.domain.model.NotificationType;
import com.amane.domain.model.RelationType;
import com.amane.domain.policy.AffinityScoringEngine.RatedAnime;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase.CatalogFeedResult;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.DiscoveryAndSequelQueryPort;
import com.amane.domain.port.out.DiscoveryAndSequelQueryPort.SequelRelationRow;
import com.amane.domain.port.out.DiscoveryAndSequelQueryPort.SequelRelationsPage;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DiscoveryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    private DiscoveryAndSequelQueryPort queryPort;
    private AnimeRepositoryPort animeRepositoryPort;
    private GetTrendingAndSeasonalUseCase trendingUseCase;
    private NotificationService notificationService;
    private SimpleMeterRegistry meterRegistry;
    private DiscoveryService service;

    @BeforeEach
    void setUp() {
        queryPort = mock(DiscoveryAndSequelQueryPort.class);
        animeRepositoryPort = mock(AnimeRepositoryPort.class);
        trendingUseCase = mock(GetTrendingAndSeasonalUseCase.class);
        notificationService = mock(NotificationService.class);
        meterRegistry = new SimpleMeterRegistry();
        service = new DiscoveryService(
                queryPort,
                animeRepositoryPort,
                trendingUseCase,
                notificationService,
                meterRegistry
        );
    }

    @Test
    void returnsColdStartTrendingInEnglishAndRecordsMicrometerMetrics() {
        UUID userId = UUID.randomUUID();
        Anime tracked = anime("Tracked", AnimeFormat.TV, List.of("Action"), List.of("MAPPA"));
        Anime trending = anime("Dandadan", AnimeFormat.TV, List.of("Action"), List.of("Science SARU"));

        when(queryPort.findAllTrackedAnimeIds(userId)).thenReturn(Set.of(tracked.id()));
        when(queryPort.findRatedAnimesByUserId(userId)).thenReturn(List.of(new RatedAnime(tracked, 9)));
        when(trendingUseCase.getTrending()).thenReturn(new CatalogFeedResult(List.of(tracked, trending), false));

        var result = service.getDiscovery(userId, 15, ExplanationLanguage.EN);
        assertThat(result.coldStart()).isTrue();
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().explanation()).contains("Featured seasonal trend");

        assertThat(meterRegistry.get("amane.discovery.requests")
                .tag("cold_start", "true")
                .tag("lang", "en")
                .counter().count()).isEqualTo(1.0);
        assertThat(meterRegistry.get("amane.discovery.latency")
                .tag("cold_start", "true")
                .timer().count()).isEqualTo(1L);
    }

    @Test
    void returnsPersonalizedAffinityRecommendationsWhenActiveHistoryExists() {
        UUID userId = UUID.randomUUID();
        Anime r1 = anime("R1", AnimeFormat.TV, List.of("Sci-Fi", "Thriller"), List.of("White Fox"));
        Anime r2 = anime("R2", AnimeFormat.TV, List.of("Sci-Fi", "Thriller"), List.of("Madhouse"));
        Anime r3 = anime("R3", AnimeFormat.TV, List.of("Sci-Fi"), List.of("White Fox"));
        Anime candidate = anime("Ergo Proxy", AnimeFormat.TV, List.of("Sci-Fi", "Thriller"), List.of("Manglobe"));

        when(queryPort.findAllTrackedAnimeIds(userId)).thenReturn(Set.of(r1.id(), r2.id(), r3.id()));
        when(queryPort.findRatedAnimesByUserId(userId)).thenReturn(List.of(
                new RatedAnime(r1, 10), new RatedAnime(r2, 9), new RatedAnime(r3, 8)
        ));
        when(queryPort.findCandidateAnimesNotInUserList(userId, 200)).thenReturn(List.of(candidate));

        var result = service.getDiscovery(userId, 15);
        assertThat(result.coldStart()).isFalse();
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().explanation()).contains("Sci-Fi");
    }

    @Test
    void retrievesMultiformatSequelFeedAndDispatchesSequelAiringAlert() {
        UUID userId = UUID.randomUUID();
        Anime followed = anime("Kimetsu no Yaiba", AnimeFormat.TV, List.of("Action"), List.of("ufotable"));
        Anime movieSequel = anime("Mugen Train", AnimeFormat.MOVIE, List.of("Action"), List.of("ufotable"));

        when(queryPort.findSequelRelationsForUser(userId, 0, 20))
                .thenReturn(new SequelRelationsPage(
                        List.of(new SequelRelationRow(followed.id(), movieSequel.id(), RelationType.SEQUEL)), 1, 1
                ));
        when(animeRepositoryPort.findById(followed.id())).thenReturn(Optional.of(followed));
        when(animeRepositoryPort.findById(movieSequel.id())).thenReturn(Optional.of(movieSequel));

        var feed = service.getSequelAlerts(userId, 0, 20);
        assertThat(feed.content()).hasSize(1);
        assertThat(feed.content().getFirst().sequelAnime().format()).isEqualTo(AnimeFormat.MOVIE);

        service.notifySequelAiring(userId, followed, movieSequel);
        verify(notificationService).notifyUser(
                eq(userId),
                eq(NotificationType.SEQUEL_AIRING_ALERT),
                any(),
                any(),
                eq("/anime/" + movieSequel.id())
        );
    }

    private Anime anime(String title, AnimeFormat format, List<String> genres, List<String> studios) {
        return new Anime(
                UUID.randomUUID(), title, format, 12, 24, AiringStatus.FINISHED,
                null, null, null, null, new BigDecimal("8.70"), CatalogStatus.LINKED, NOW,
                null, List.of(), genres, studios, null, null
        );
    }
}
