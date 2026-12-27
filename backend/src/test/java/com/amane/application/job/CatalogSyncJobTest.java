package com.amane.application.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.application.service.NotificationService;
import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.NotificationType;
import com.amane.domain.model.SequelAlertStage;
import com.amane.domain.port.out.AnimeCatalogPort;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.SequelAlertDeliveryPort;
import com.amane.domain.port.out.SequelAlertDeliveryPort.UndeliveredSequelAlert;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CatalogSyncJobTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    private AnimeCatalogPort animeCatalogPort;
    private AnimeRepositoryPort animeRepositoryPort;
    private SequelAlertDeliveryPort sequelAlertDeliveryPort;
    private NotificationService notificationService;
    private CatalogSyncJob job;

    @BeforeEach
    void setUp() {
        animeCatalogPort = mock(AnimeCatalogPort.class);
        animeRepositoryPort = mock(AnimeRepositoryPort.class);
        sequelAlertDeliveryPort = mock(SequelAlertDeliveryPort.class);
        notificationService = mock(NotificationService.class);
        ClockPort clockPort = () -> NOW;
        job = new CatalogSyncJob(
                animeCatalogPort,
                animeRepositoryPort,
                sequelAlertDeliveryPort,
                notificationService,
                clockPort
        );
    }

    @Test
    void pausesSyncImmediatelyWhenRateLimitBudgetLow() {
        when(animeCatalogPort.shouldPauseBackgroundSync()).thenReturn(true);

        int count = job.syncTrackedStaleAnimes();

        assertThat(count).isZero();
        verify(animeRepositoryPort, never()).findTrackedStaleAnimes(any(), any(), anyInt());
    }

    @Test
    void syncsStaleTrackedAnimesAndDispatchesIdempotentSequelAlerts() {
        when(animeCatalogPort.shouldPauseBackgroundSync()).thenReturn(false);
        Anime staleAiring = new Anime(
                UUID.randomUUID(), "One Piece", AnimeFormat.TV, null, 24,
                AiringStatus.AIRING, null, null, null, null, null,
                CatalogStatus.LINKED, NOW.minusSeconds(36000),
                new ExternalIds("21", "21"), List.of(), List.of(), List.of(), null, null
        );
        ExternalAnimeData refreshed = new ExternalAnimeData(
                "21", "21", "One Piece", AnimeFormat.TV, null, 24,
                AiringStatus.AIRING, null, null, null, null, null,
                List.of(), List.of(), List.of(), List.of()
        );
        when(animeRepositoryPort.findTrackedStaleAnimes(eq(AiringStatus.AIRING), any(), anyInt()))
                .thenReturn(List.of(staleAiring));
        when(animeRepositoryPort.findTrackedStaleAnimes(eq(AiringStatus.NOT_YET_AIRED), any(), anyInt()))
                .thenReturn(List.of());
        when(animeRepositoryPort.findTrackedStaleAnimes(eq(AiringStatus.FINISHED), any(), anyInt()))
                .thenReturn(List.of());
        when(animeCatalogPort.fetchByExternalId("21")).thenReturn(Optional.of(refreshed));

        UUID userId = UUID.randomUUID();
        UUID sequelId = UUID.randomUUID();
        UndeliveredSequelAlert alert = new UndeliveredSequelAlert(
                userId, UUID.randomUUID(), "Frieren", sequelId, "Frieren S2",
                AiringStatus.AIRING, SequelAlertStage.AIRING
        );
        when(sequelAlertDeliveryPort.findUndeliveredAlerts(anyInt())).thenReturn(List.of(alert));
        when(sequelAlertDeliveryPort.markAlertDelivered(userId, sequelId, SequelAlertStage.AIRING, NOW))
                .thenReturn(true);

        int count = job.syncTrackedStaleAnimes();

        assertThat(count).isEqualTo(1);
        verify(animeRepositoryPort).upsertFromExternal(refreshed, NOW);
        verify(notificationService).notifyUser(
                eq(userId),
                eq(NotificationType.SEQUEL_AIRING_ALERT),
                eq("Secuela en emisión"),
                any(),
                eq("/anime/" + sequelId)
        );
    }
}
