package com.amane.application.job;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.port.out.AnimeCatalogPort;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scoped background synchronization job refreshing only tracked animes whose L2 TTL has expired,
 * automatically pausing when external rate-limit budget is low (ADR-003, F-NOT-001).
 */
@Service
public class CatalogSyncJob {

    private static final Logger log = LoggerFactory.getLogger(CatalogSyncJob.class);
    private static final int AIRING_BATCH_SIZE = 10;
    private static final int NOT_YET_AIRED_BATCH_SIZE = 10;
    private static final int FINISHED_BATCH_SIZE = 5;

    private final AnimeCatalogPort animeCatalogPort;
    private final AnimeRepositoryPort animeRepositoryPort;
    private final ClockPort clockPort;

    public CatalogSyncJob(
            AnimeCatalogPort animeCatalogPort,
            AnimeRepositoryPort animeRepositoryPort,
            ClockPort clockPort
    ) {
        this.animeCatalogPort = animeCatalogPort;
        this.animeRepositoryPort = animeRepositoryPort;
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
        return synced;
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
}
