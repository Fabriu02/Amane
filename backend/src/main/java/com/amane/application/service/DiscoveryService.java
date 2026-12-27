package com.amane.application.service;

import com.amane.domain.model.Anime;
import com.amane.domain.model.ExplanationLanguage;
import com.amane.domain.model.NotificationType;
import com.amane.domain.policy.AffinityScoringEngine;
import com.amane.domain.policy.AffinityScoringEngine.RatedAnime;
import com.amane.domain.port.in.catalog.GetSequelFeedUseCase;
import com.amane.domain.port.in.catalog.GetTrendingAndSeasonalUseCase;
import com.amane.domain.port.in.discovery.GetAffinityRecommendationsUseCase;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.DiscoveryAndSequelQueryPort;
import com.amane.domain.port.out.DiscoveryAndSequelQueryPort.SequelRelationsPage;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates personalized affinity discovery (with bilingual ES/EN explanations, cold-start fallback,
 * and Micrometer telemetry) and multiformat sequel alerts (F-REC-001, F-NOT-001, ADR-009).
 */
@Service
public class DiscoveryService implements GetAffinityRecommendationsUseCase, GetSequelFeedUseCase {

    private static final int MAX_CANDIDATE_POOL = 200;

    private final DiscoveryAndSequelQueryPort queryPort;
    private final AnimeRepositoryPort animeRepositoryPort;
    private final GetTrendingAndSeasonalUseCase trendingUseCase;
    private final NotificationService notificationService;
    private final MeterRegistry meterRegistry;
    private final AffinityScoringEngine scoringEngine = new AffinityScoringEngine();

    public DiscoveryService(
            DiscoveryAndSequelQueryPort queryPort,
            AnimeRepositoryPort animeRepositoryPort,
            GetTrendingAndSeasonalUseCase trendingUseCase,
            NotificationService notificationService,
            MeterRegistry meterRegistry
    ) {
        this.queryPort = queryPort;
        this.animeRepositoryPort = animeRepositoryPort;
        this.trendingUseCase = trendingUseCase;
        this.notificationService = notificationService;
        this.meterRegistry = meterRegistry;
    }

    @Override
    @Transactional(readOnly = true)
    public DiscoveryResult getDiscovery(UUID userId, int limit, ExplanationLanguage language) {
        ExplanationLanguage lang = language == null ? ExplanationLanguage.ES : language;
        Timer.Sample sample = Timer.start(meterRegistry);

        Set<UUID> excludedIds = queryPort.findAllTrackedAnimeIds(userId);
        List<RatedAnime> ratedAnimes = queryPort.findRatedAnimesByUserId(userId);
        boolean coldStart = scoringEngine.isColdStart(ratedAnimes);

        DiscoveryResult result;
        if (coldStart) {
            String explanation = AffinityScoringEngine.coldStartExplanation(lang);
            List<DiscoveryItem> coldStartItems = trendingUseCase.getTrending().items().stream()
                    .filter(anime -> !excludedIds.contains(anime.id())) // RN-010
                    .limit(limit)
                    .map(anime -> new DiscoveryItem(anime, explanation))
                    .toList();
            result = new DiscoveryResult(true, coldStartItems);
        } else {
            List<Anime> candidates = queryPort.findCandidateAnimesNotInUserList(userId, MAX_CANDIDATE_POOL);
            List<DiscoveryItem> items = scoringEngine
                    .rankCandidates(ratedAnimes, candidates, excludedIds, limit, lang)
                    .stream()
                    .map(scored -> new DiscoveryItem(scored.anime(), scored.explanation()))
                    .toList();
            result = new DiscoveryResult(false, items);
        }

        String langTag = lang.name().toLowerCase();
        String coldStartTag = String.valueOf(coldStart);
        Counter.builder("amane.discovery.requests")
                .tag("cold_start", coldStartTag)
                .tag("lang", langTag)
                .register(meterRegistry)
                .increment();
        sample.stop(Timer.builder("amane.discovery.latency")
                .tag("cold_start", coldStartTag)
                .register(meterRegistry));

        return result;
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
