package com.amane.application.service;

import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEpisode;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.EpisodeCommunityScore;
import com.amane.domain.model.ExternalEpisodeData;
import com.amane.domain.policy.BayesianEpisodeScoreCalculator;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase;
import com.amane.domain.port.in.tracker.ManageAnimeEpisodeRatingUseCase;
import com.amane.domain.port.out.AnimeEpisodeCatalogPort;
import com.amane.domain.port.out.AnimeEpisodeCatalogPort.EpisodeFetchResult;
import com.amane.domain.port.out.AnimeEpisodeRatingRepositoryPort;
import com.amane.domain.port.out.AnimeEpisodeRatingRepositoryPort.EpisodeVoteStats;
import com.amane.domain.port.out.AnimeEpisodeRepositoryPort;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.stereotype.Service;

/**
 * Orquestador de catálogo híbrido de episodios (Jikan v4 + fallback determinístico),
 * puntuación comunitaria bayesiana en tiempo real (C = 5) y validación de emisión (ADR-012).
 */
@Service
public class EpisodeService implements GetAnimeEpisodesUseCase, ManageAnimeEpisodeRatingUseCase {

    private static final int MAX_FALLBACK_EPISODE_NUMBER = 2000;
    private static final int DEFAULT_PAGE_SIZE = 25;
    private static final int SYNC_LOCK_STRIPES = 64;

    private final AnimeRepositoryPort animeRepositoryPort;
    private final AnimeEpisodeCatalogPort episodeCatalogPort;
    private final AnimeEpisodeRepositoryPort episodeRepositoryPort;
    private final AnimeEpisodeRatingRepositoryPort ratingRepositoryPort;
    private final ClockPort clockPort;
    private final BayesianEpisodeScoreCalculator scoreCalculator = new BayesianEpisodeScoreCalculator();
    private final ReentrantLock[] syncLocks = createSyncLocks();

    public EpisodeService(
            AnimeRepositoryPort animeRepositoryPort,
            AnimeEpisodeCatalogPort episodeCatalogPort,
            AnimeEpisodeRepositoryPort episodeRepositoryPort,
            AnimeEpisodeRatingRepositoryPort ratingRepositoryPort,
            ClockPort clockPort
    ) {
        this.animeRepositoryPort = animeRepositoryPort;
        this.episodeCatalogPort = episodeCatalogPort;
        this.episodeRepositoryPort = episodeRepositoryPort;
        this.ratingRepositoryPort = ratingRepositoryPort;
        this.clockPort = clockPort;
    }

    @Override
    public AnimeEpisodesOverview getAnimeEpisodes(UUID animeId, UUID optionalViewerId, int page, int size) {
        Anime anime = loadAnimeOrThrow(animeId);
        Instant now = clockPort.nowUtc();
        SyncOutcome sync = ensureEpisodesHydrated(anime, now);

        int safePage = Math.max(page, 0);
        int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : size;

        List<AnimeEpisode> episodes = safeList(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(animeId));
        Map<Integer, EpisodeVoteStats> voteStats = safeMap(ratingRepositoryPort.findVoteStatsByAnime(animeId));
        Map<Integer, Integer> userScores = optionalViewerId == null
                ? Map.of()
                : safeMap(ratingRepositoryPort.findUserScoresByAnime(optionalViewerId, animeId));

        LocalDate todayUtc = clockPort.todayUtc();
        List<ComputedEpisode> computed = new ArrayList<>();
        for (AnimeEpisode episode : episodes) {
            EpisodeVoteStats stats = voteStats.getOrDefault(episode.episodeNumber(), EpisodeVoteStats.empty());
            EpisodeCommunityScore community = scoreCalculator.calculate(
                    stats.voteCount(),
                    stats.averageScore(),
                    anime
            );
            boolean aired = episode.isAired(anime.airingStatus(), todayUtc);
            Integer userScore = userScores.get(episode.episodeNumber());
            computed.add(new ComputedEpisode(episode, aired, community, userScore));
        }

        EpisodesSummary summary = buildSummary(anime, computed, sync.catalogDegraded());
        List<EpisodeHeatmapCell> heatmap = computed.stream()
                .map(this::toHeatmapCell)
                .toList();
        EpisodePage pageResult = buildPage(computed, safePage, safeSize);
        return new AnimeEpisodesOverview(anime.id(), summary, heatmap, pageResult);
    }

    @Override
    public AnimeEpisodeView rateEpisode(UUID userId, UUID animeId, int episodeNumber, int score) {
        validateScore(score);
        if (episodeNumber < 1) {
            throw new DomainRuleViolationException(
                    "EPISODE_OUT_OF_RANGE",
                    "Episode number must be greater than or equal to 1."
            );
        }

        Anime anime = loadAnimeOrThrow(animeId);
        Instant now = clockPort.nowUtc();
        LocalDate todayUtc = clockPort.todayUtc();

        if (anime.airingStatus() == AiringStatus.NOT_YET_AIRED) {
            throw new DomainRuleViolationException(
                    "EPISODE_NOT_YET_AIRED",
                    "This anime has not aired yet."
            );
        }
        if (anime.totalEpisodes() != null && episodeNumber > anime.totalEpisodes()) {
            throw new DomainRuleViolationException(
                    "EPISODE_OUT_OF_RANGE",
                    "Episode number exceeds the total episodes of this anime."
            );
        }

        SyncOutcome sync = ensureEpisodesHydrated(anime, now);
        AnimeEpisode episode = resolveRateableEpisode(anime, episodeNumber, sync, now, todayUtc);

        ratingRepositoryPort.saveOrUpdate(userId, animeId, episodeNumber, score, now);
        EpisodeVoteStats stats = ratingRepositoryPort.findVoteStatsForEpisode(animeId, episodeNumber);
        EpisodeCommunityScore community = scoreCalculator.calculate(
                stats.voteCount(),
                stats.averageScore(),
                anime
        );
        boolean aired = episode.isAired(anime.airingStatus(), todayUtc);
        return toView(episode, aired, community, score);
    }

    @Override
    public AnimeEpisodeView deleteEpisodeRating(UUID userId, UUID animeId, int episodeNumber) {
        if (episodeNumber < 1) {
            throw new DomainRuleViolationException(
                    "EPISODE_OUT_OF_RANGE",
                    "Episode number must be greater than or equal to 1."
            );
        }
        Anime anime = loadAnimeOrThrow(animeId);
        Instant now = clockPort.nowUtc();
        LocalDate todayUtc = clockPort.todayUtc();
        ensureEpisodesHydrated(anime, now);

        AnimeEpisode episode = episodeRepositoryPort.findByAnimeIdAndNumber(animeId, episodeNumber)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "EPISODE_NOT_FOUND",
                        "Episode not found: " + episodeNumber
                ));

        ratingRepositoryPort.deleteByUserAndEpisode(userId, animeId, episodeNumber);
        EpisodeVoteStats stats = ratingRepositoryPort.findVoteStatsForEpisode(animeId, episodeNumber);
        EpisodeCommunityScore community = scoreCalculator.calculate(
                stats.voteCount(),
                stats.averageScore(),
                anime
        );
        boolean aired = episode.isAired(anime.airingStatus(), todayUtc);
        return toView(episode, aired, community, null);
    }

    private AnimeEpisode resolveRateableEpisode(
            Anime anime,
            int episodeNumber,
            SyncOutcome sync,
            Instant now,
            LocalDate todayUtc
    ) {
        Optional<AnimeEpisode> existing = episodeRepositoryPort.findByAnimeIdAndNumber(anime.id(), episodeNumber);
        if (existing.isPresent()) {
            AnimeEpisode episode = existing.get();
            if (!episode.isAired(anime.airingStatus(), todayUtc)) {
                throw new DomainRuleViolationException(
                        "EPISODE_NOT_YET_AIRED",
                        "Episode " + episodeNumber + " has not aired yet."
                );
            }
            return episode;
        }

        if (anime.airingStatus() != AiringStatus.AIRING) {
            throw new DomainRuleViolationException(
                    "EPISODE_OUT_OF_RANGE",
                    "Episode " + episodeNumber + " does not exist for this anime."
            );
        }

        List<AnimeEpisode> knownEpisodes = safeList(
                episodeRepositoryPort.findAllByAnimeIdOrderByNumber(anime.id())
        );
        int maxKnown = knownEpisodes.stream()
                .mapToInt(AnimeEpisode::episodeNumber)
                .max()
                .orElse(0);
        if (sync.synced() && sync.authoritative() && episodeNumber > maxKnown) {
            throw new DomainRuleViolationException(
                    "EPISODE_NOT_YET_AIRED",
                    "Episode " + episodeNumber + " has not aired yet."
            );
        }

        int cap = anime.totalEpisodes() != null ? anime.totalEpisodes() : MAX_FALLBACK_EPISODE_NUMBER;
        if (episodeNumber > cap) {
            throw new DomainRuleViolationException(
                    "EPISODE_OUT_OF_RANGE",
                    "Episode number exceeds the supported range for this anime."
            );
        }

        ExternalEpisodeData slot = new ExternalEpisodeData(
                episodeNumber,
                null,
                null,
                null,
                false,
                false,
                null
        );
        episodeRepositoryPort.upsertEpisodes(anime.id(), List.of(slot), now);
        return episodeRepositoryPort.findByAnimeIdAndNumber(anime.id(), episodeNumber)
                .orElseGet(() -> new AnimeEpisode(
                        null,
                        anime.id(),
                        episodeNumber,
                        null,
                        null,
                        null,
                        false,
                        false,
                        null,
                        now
                ));
    }

    private SyncOutcome ensureEpisodesHydrated(Anime anime, Instant now) {
        Optional<Instant> fastSyncedAt = episodeRepositoryPort.findEpisodesSyncedAt(anime.id());
        if (isSyncFresh(fastSyncedAt, anime.airingStatus(), now)) {
            return new SyncOutcome(false, false, true, isAuthoritativeExternal(anime));
        }

        ReentrantLock lock = syncLocks[Math.floorMod(anime.id().hashCode(), SYNC_LOCK_STRIPES)];
        lock.lock();
        try {
            Optional<Instant> syncedAtOpt = episodeRepositoryPort.findEpisodesSyncedAt(anime.id());
            if (isSyncFresh(syncedAtOpt, anime.airingStatus(), now)) {
                return new SyncOutcome(false, false, true, isAuthoritativeExternal(anime));
            }
            return performEpisodesSync(anime, syncedAtOpt, now);
        } finally {
            lock.unlock();
        }
    }

    private SyncOutcome performEpisodesSync(Anime anime, Optional<Instant> syncedAtOpt, Instant now) {
        if (anime.airingStatus() == AiringStatus.NOT_YET_AIRED) {
            if (safeList(episodeRepositoryPort.findAllByAnimeIdOrderByNumber(anime.id())).isEmpty()) {
                episodeRepositoryPort.updateEpisodesSyncedAt(anime.id(), now);
            }
            return new SyncOutcome(false, false, true, false);
        }

        String malId = anime.externalIds().malId();
        boolean canQueryExternal = isAuthoritativeExternal(anime);

        List<ExternalEpisodeData> externalEpisodes = List.of();
        boolean degraded = false;
        if (canQueryExternal) {
            try {
                EpisodeFetchResult result = episodeCatalogPort.fetchEpisodesByMalId(malId);
                if (result != null) {
                    externalEpisodes = safeList(result.episodes());
                    degraded = result.degraded();
                }
            } catch (RuntimeException ex) {
                degraded = true;
            }
        }

        List<ExternalEpisodeData> combined = buildCombinedEpisodes(anime, externalEpisodes);
        if (!combined.isEmpty()) {
            episodeRepositoryPort.upsertEpisodes(anime.id(), combined, now);
        }

        boolean hadPriorSync = syncedAtOpt.isPresent();
        if (!degraded) {
            episodeRepositoryPort.updateEpisodesSyncedAt(anime.id(), now);
            return new SyncOutcome(false, false, true, canQueryExternal);
        }

        boolean catalogDegraded = !hadPriorSync;
        return new SyncOutcome(catalogDegraded, true, hadPriorSync, false);
    }

    private boolean isSyncFresh(Optional<Instant> syncedAtOpt, AiringStatus airingStatus, Instant now) {
        return syncedAtOpt.isPresent()
                && !syncedAtOpt.get().plus(episodeTtl(airingStatus)).isBefore(now);
    }

    private boolean isAuthoritativeExternal(Anime anime) {
        return anime.catalogStatus() == CatalogStatus.LINKED
                && anime.externalIds().malId() != null
                && !anime.externalIds().malId().isBlank();
    }

    private static ReentrantLock[] createSyncLocks() {
        ReentrantLock[] locks = new ReentrantLock[SYNC_LOCK_STRIPES];
        for (int i = 0; i < SYNC_LOCK_STRIPES; i++) {
            locks[i] = new ReentrantLock();
        }
        return locks;
    }

    private List<ExternalEpisodeData> buildCombinedEpisodes(Anime anime, List<ExternalEpisodeData> externalEpisodes) {
        TreeMap<Integer, ExternalEpisodeData> byNumber = new TreeMap<>();
        for (ExternalEpisodeData data : externalEpisodes) {
            if (data != null && data.episodeNumber() > 0) {
                byNumber.putIfAbsent(data.episodeNumber(), data);
            }
        }

        if (anime.airingStatus() == AiringStatus.FINISHED) {
            int expectedTotal = anime.totalEpisodes() != null
                    ? anime.totalEpisodes()
                    : (anime.format() == AnimeFormat.MOVIE ? 1 : byNumber.size());
            LocalDate fallbackAired = anime.format() == AnimeFormat.MOVIE ? anime.startDate() : null;
            for (int i = 1; i <= expectedTotal; i++) {
                byNumber.putIfAbsent(i, new ExternalEpisodeData(
                        i,
                        null,
                        null,
                        fallbackAired,
                        false,
                        false,
                        null
                ));
            }
        } else if (anime.airingStatus() == AiringStatus.AIRING
                && byNumber.isEmpty()
                && anime.totalEpisodes() != null) {
            for (int i = 1; i <= anime.totalEpisodes(); i++) {
                byNumber.put(i, new ExternalEpisodeData(
                        i,
                        null,
                        null,
                        null,
                        false,
                        false,
                        null
                ));
            }
        }

        return new ArrayList<>(byNumber.values());
    }

    private EpisodesSummary buildSummary(Anime anime, List<ComputedEpisode> computed, boolean catalogDegraded) {
        int airedCount = 0;
        int ratedCount = 0;
        ComputedEpisode highest = null;
        ComputedEpisode lowest = null;

        for (ComputedEpisode item : computed) {
            if (item.aired()) {
                airedCount++;
            }
            if (item.community().voteCount() > 0) {
                ratedCount++;
            }
            if (item.community().communityScore() == null) {
                continue;
            }
            if (highest == null || isHigherRanked(item, highest)) {
                highest = item;
            }
            if (lowest == null || isLowerRanked(item, lowest)) {
                lowest = item;
            }
        }

        return new EpisodesSummary(
                anime.totalEpisodes(),
                computed.size(),
                airedCount,
                ratedCount,
                highest == null ? null : highest.episode().episodeNumber(),
                highest == null ? null : highest.community().communityScore(),
                lowest == null ? null : lowest.episode().episodeNumber(),
                lowest == null ? null : lowest.community().communityScore(),
                catalogDegraded
        );
    }

    private boolean isHigherRanked(ComputedEpisode candidate, ComputedEpisode current) {
        int scoreCmp = candidate.community().communityScore()
                .compareTo(current.community().communityScore());
        if (scoreCmp != 0) {
            return scoreCmp > 0;
        }
        int votesCmp = Long.compare(candidate.community().voteCount(), current.community().voteCount());
        if (votesCmp != 0) {
            return votesCmp > 0;
        }
        return candidate.episode().episodeNumber() < current.episode().episodeNumber();
    }

    private boolean isLowerRanked(ComputedEpisode candidate, ComputedEpisode current) {
        int scoreCmp = candidate.community().communityScore()
                .compareTo(current.community().communityScore());
        if (scoreCmp != 0) {
            return scoreCmp < 0;
        }
        int votesCmp = Long.compare(candidate.community().voteCount(), current.community().voteCount());
        if (votesCmp != 0) {
            return votesCmp > 0;
        }
        return candidate.episode().episodeNumber() < current.episode().episodeNumber();
    }

    private EpisodePage buildPage(List<ComputedEpisode> computed, int page, int size) {
        long totalElements = computed.size();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        long fromLong = (long) page * size;
        List<AnimeEpisodeItem> content;
        if (fromLong >= totalElements) {
            content = List.of();
        } else {
            int from = (int) fromLong;
            int to = Math.min(from + size, computed.size());
            content = computed.subList(from, to).stream()
                    .map(this::toItem)
                    .toList();
        }
        return new EpisodePage(page, size, totalElements, totalPages, content);
    }

    private EpisodeHeatmapCell toHeatmapCell(ComputedEpisode item) {
        AnimeEpisode ep = item.episode();
        return new EpisodeHeatmapCell(
                ep.episodeNumber(),
                ep.title(),
                item.aired(),
                ep.filler(),
                ep.recap(),
                item.community().communityScore(),
                item.community().voteCount(),
                item.community().confidenceLabel(),
                ep.externalScore(),
                item.userScore()
        );
    }

    private AnimeEpisodeItem toItem(ComputedEpisode item) {
        AnimeEpisode ep = item.episode();
        return new AnimeEpisodeItem(
                ep.episodeNumber(),
                ep.title(),
                ep.romanjiTitle(),
                ep.airedDate(),
                item.aired(),
                ep.filler(),
                ep.recap(),
                item.community().communityScore(),
                item.community().voteCount(),
                item.community().confidenceLabel(),
                ep.externalScore(),
                item.userScore()
        );
    }

    private AnimeEpisodeView toView(
            AnimeEpisode ep,
            boolean aired,
            EpisodeCommunityScore community,
            Integer userScore
    ) {
        return new AnimeEpisodeView(
                ep.episodeNumber(),
                ep.title(),
                ep.romanjiTitle(),
                ep.airedDate(),
                aired,
                ep.filler(),
                ep.recap(),
                community.communityScore(),
                community.voteCount(),
                community.confidenceLabel(),
                ep.externalScore(),
                userScore
        );
    }

    private void validateScore(int score) {
        if (score < 1 || score > 10) {
            throw new DomainRuleViolationException(
                    "INVALID_EPISODE_SCORE",
                    "Episode score must be between 1 and 10 (RN-004)."
            );
        }
    }

    private Duration episodeTtl(AiringStatus status) {
        return switch (status) {
            case FINISHED -> Duration.ofDays(7);
            case AIRING -> Duration.ofHours(12);
            case NOT_YET_AIRED -> Duration.ofHours(24);
        };
    }

    private Anime loadAnimeOrThrow(UUID animeId) {
        return animeRepositoryPort.findById(animeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "ANIME_NOT_FOUND",
                        "Anime not found: " + animeId
                ));
    }

    private static <T> List<T> safeList(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static <K, V> Map<K, V> safeMap(Map<K, V> map) {
        return map == null ? Map.of() : map;
    }

    private record SyncOutcome(
            boolean catalogDegraded,
            boolean degraded,
            boolean synced,
            boolean authoritative
    ) {
    }

    private record ComputedEpisode(
            AnimeEpisode episode,
            boolean aired,
            EpisodeCommunityScore community,
            Integer userScore
    ) {
    }
}
