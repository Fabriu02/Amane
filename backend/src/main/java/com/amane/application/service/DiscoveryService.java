package com.amane.application.service;

import com.amane.domain.model.Anime;
import com.amane.domain.model.NotificationType;
import com.amane.domain.policy.AffinityScoringEngine;
import com.amane.domain.policy.AffinityScoringEngine.RatedAnime;
import com.amane.domain.port.in.catalog.GetSequelFeedUseCase;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase;
import com.amane.domain.port.in.discovery.GetAffinityRecommendationsUseCase;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.DiscoveryAndSequelQueryPort;
import com.amane.domain.port.out.DiscoveryAndSequelQueryPort.SequelRelationsPage;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates personalized affinity discovery (with cold-start fallback) and multiformat sequel alerts
 * (F-REC-001, F-NOT-001, RN-010, RN-036..038, RN-043).
 */
@Service
public class DiscoveryService implements GetAffinityRecommendationsUseCase, GetSequelFeedUseCase {

    private static final int MAX_CANDIDATE_POOL = 200;
    private static final String COLD_START_EXPLANATION =
            "Tendencia destacada de la temporada para ayudarte a calibrar tus preferencias";

    private final DiscoveryAndSequelQueryPort queryPort;
    private final AnimeRepositoryPort animeRepositoryPort;
    private final GetTrendingAndSeasonalUseCase trendingUseCase;
    private final NotificationService notificationService;
    private final AffinityScoringEngine scoringEngine = new AffinityScoringEngine();

    public DiscoveryService(
            DiscoveryAndSequelQueryPort queryPort,
            AnimeRepositoryPort animeRepositoryPort,
            GetTrendingAndSeasonalUseCase trendingUseCase,
            NotificationService notificationService
    ) {
        this.queryPort = queryPort;
        this.animeRepositoryPort = animeRepositoryPort;
        this.trendingUseCase = trendingUseCase;
        this.notificationService = notificationService;
    }

    @Override
    @Transactional(readOnly = true)
    public DiscoveryResult getDiscovery(UUID userId, int limit) {
        Set<UUID> excludedIds = queryPort.findAllTrackedAnimeIds(userId);
        List<RatedAnime> ratedAnimes = queryPort.findRatedAnimesByUserId(userId);

        if (scoringEngine.isColdStart(ratedAnimes)) {
            List<DiscoveryItem> coldStartItems = trendingUseCase.getTrending().items().stream()
                    .filter(anime -> !excludedIds.contains(anime.id())) // RN-010
                    .limit(limit)
                    .map(anime -> new DiscoveryItem(anime, COLD_START_EXPLANATION))
                    .toList();
            return new DiscoveryResult(true, coldStartItems);
        }

        List<Anime> candidates = queryPort.findCandidateAnimesNotInUserList(userId, MAX_CANDIDATE_POOL);
        List<DiscoveryItem> items = scoringEngine.rankCandidates(ratedAnimes, candidates, excludedIds, limit).stream()
                .map(scored -> new DiscoveryItem(scored.anime(), scored.explanation()))
                .toList();
        return new DiscoveryResult(false, items);
    }

    @Override
    @Transactional(readOnly = true)
    public SequelAlertPageResult getSequelAlerts(UUID userId, int page, int size) {
        SequelRelationsPage relations = queryPort.findSequelRelationsForUser(userId, page, size);
        List<SequelAlertView> content = relations.content().stream()
                .map(row -> {
                    Optional<Anime> followed = animeRepositoryPort.findById(row.followedAnimeId());
                    Optional<Anime> sequel = animeRepositoryPort.findById(row.sequelAnimeId());
                    if (followed.isEmpty() || sequel.isEmpty()) {
                        return null;
                    }
                    return new SequelAlertView(followed.get(), sequel.get(), row.relationType());
                })
                .filter(v -> v != null)
                .toList();

        return new SequelAlertPageResult(
                content,
                page,
                size,
                relations.totalElements(),
                relations.totalPages()
        );
    }

    /**
     * Emits an In-App SEQUEL_AIRING_ALERT notification (and optional opt-in email via AFTER_COMMIT) (F-NOT-001, RN-017..018, RN-043).
     */
    @Transactional
    public void notifySequelAiring(UUID userId, Anime followedAnime, Anime sequelAnime) {
        notificationService.notifyUser(
                userId,
                NotificationType.SEQUEL_AIRING_ALERT,
                "Nueva secuela disponible",
                sequelAnime.canonicalTitle() + " (continuación de " + followedAnime.canonicalTitle() + ") ya está disponible.",
                "/anime/" + sequelAnime.id()
        );
    }
}
