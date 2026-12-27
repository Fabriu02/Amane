package com.amane.application.job;

import com.amane.application.service.NotificationService;
import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.ExternalAnimeData;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scoped background synchronization job refreshing tracked stale animes and emitting
 * strictly idempotent SEQUEL_AIRING_ALERT notifications via sequel_alert_deliveries (ADR-003, ADR-009, F-NOT-001).
 */
@Service
public class CatalogSyncJob {

    private static final Logger log = LoggerFactory.getLogger(CatalogSyncJob.class);
    private static final int AIRING_BATCH_SIZE = 10;
    private static final int NOT_YET_AIRED_BATCH_SIZE = 10;
    private static final int FINISHED_BATCH_SIZE = 5;
    private static final int ALERT_DELIVERY_BATCH_SIZE = 100;

    private final AnimeCatalogPort animeCatalogPort;
    private final AnimeRepositoryPort animeRepositoryPort;
    private final SequelAlertDeliveryPort sequelAlertDeliveryPort;
    private final NotificationService notificationService;
    private final ClockPort clockPort;

    public CatalogSyncJob(
            AnimeCatalogPort animeCatalogPort,
            AnimeRepositoryPort animeRepositoryPort,
            SequelAlertDeliveryPort sequelAlertDeliveryPort,
            NotificationService notificationService,
            ClockPort clockPort
    ) {
        this.animeCatalogPort = animeCatalogPort;
        this.animeRepositoryPort = animeRepositoryPort;
        this.sequelAlertDeliveryPort = sequelAlertDeliveryPort;
        this.notificationService = notificationService;
        this.clockPort = clockPort;
    }

    @Transactional
    public int syncTrackedStaleAnimes() {
        if (animeCatalogPort.shouldPauseBackgroundSync()) {
            log.info("Skipping catalog sync cycle: external rate-limit budget reserved for interactive searches.");
            return 0;
        }

        Instant now = clockPort.nowUtc();
        int synced = 0;
        synced += syncBatch(AiringStatus.AIRING, now, AIRING_BATCH_SIZE);
        synced += syncBatch(AiringStatus.NOT_YET_AIRED, now, NOT_YET_AIRED_BATCH_SIZE);
        synced += syncBatch(AiringStatus.FINISHED, now, FINISHED_BATCH_SIZE);

        dispatchUndeliveredSequelAlerts(now);
        return synced;
    }

    @Transactional
    public int dispatchUndeliveredSequelAlerts(Instant now) {
        List<UndeliveredSequelAlert> pendingAlerts =
                sequelAlertDeliveryPort.findUndeliveredAlerts(ALERT_DELIVERY_BATCH_SIZE);
        int delivered = 0;
        for (UndeliveredSequelAlert alert : pendingAlerts) {
            if (sequelAlertDeliveryPort.markAlertDelivered(
                    alert.followerUserId(),
                    alert.sequelAnimeId(),
                    alert.stage(),
                    now
            )) {
                String title = alert.stage() == SequelAlertStage.AIRING
                        ? "Secuela en emisión"
                        : "Nueva secuela anunciada";
                String message = alert.stage() == SequelAlertStage.AIRING
                        ? alert.sequelTitle() + " (continuación de " + alert.followedTitle() + ") comenzó su emisión."
                        : "Se anunció " + alert.sequelTitle() + " (vinculada a " + alert.followedTitle() + ").";
                notificationService.notifyUser(
                        alert.followerUserId(),
                        NotificationType.SEQUEL_AIRING_ALERT,
                        title,
                        truncate(message, 280),
                        "/anime/" + alert.sequelAnimeId()
                );
                delivered++;
            }
        }
        return delivered;
    }

    private int syncBatch(AiringStatus status, Instant now, int batchSize) {
        if (animeCatalogPort.shouldPauseBackgroundSync()) {
            return 0;
        }
        Instant staleBefore = now.minus(status.syncTtl());
        List<Anime> stale = animeRepositoryPort.findTrackedStaleAnimes(status, staleBefore, batchSize);
        int count = 0;
        for (Anime anime : stale) {
            if (animeCatalogPort.shouldPauseBackgroundSync()) {
                break;
            }
            String anilistId = anime.externalIds().anilistId();
            if (anilistId == null || anilistId.isBlank()) {
                continue;
            }
            try {
                Optional<ExternalAnimeData> refreshed = animeCatalogPort.fetchByExternalId(anilistId);
                if (refreshed.isPresent()) {
                    animeRepositoryPort.upsertFromExternal(refreshed.get(), now);
                    count++;
                }
            } catch (RuntimeException ex) {
                log.warn("Background sync failed for animeId={}: {}", anime.id(), ex.getMessage());
                break;
            }
        }
        return count;
    }

    private String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
