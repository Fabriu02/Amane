package com.amane.domain.policy;

import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.FormatStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.GenreStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ReleaseDecadeStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.ScoreBucketView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.StudioStatView;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase.UserTrackerStatsView;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure on-read analytics policy for advanced user profile statistics (F-PRF-001, RN-041, RN-047, ADR-013).
 */
public class ProfileAnalyticsCalculator {

    private static final int MOVIE_FALLBACK_MINUTES = 90;
    private static final int DEFAULT_FALLBACK_MINUTES = 24;
    private static final int MAX_TOP_GENRES = 8;
    private static final int MAX_TOP_STUDIOS = 5;

    /**
     * Hydrated tracker entry paired with its L2 catalog metadata.
     */
    public record EntryAnime(AnimeEntry entry, Anime anime) {
        public EntryAnime {
            Objects.requireNonNull(entry, "entry must not be null");
            Objects.requireNonNull(anime, "anime must not be null");
        }
    }

    public UserTrackerStatsView calculate(List<EntryAnime> items) {
        List<EntryAnime> safeItems = items == null ? List.of() : items;

        int watching = 0;
        int completed = 0;
        int planning = 0;
        int onHold = 0;
        int dropped = 0;
        int episodes = 0;
        int rewatches = 0;
        long scoreSum = 0L;
        int scoredCount = 0;
        long totalMinutes = 0L;
        int[] buckets = new int[11];

        for (EntryAnime item : safeItems) {
            AnimeEntry entry = item.entry();
            switch (entry.getStatus()) {
                case WATCHING -> watching++;
                case COMPLETED -> completed++;
                case PLANNING -> planning++;
                case ON_HOLD -> onHold++;
                case DROPPED -> dropped++;
            }
            episodes += entry.getEpisodesWatched();
            rewatches += entry.getRewatchCount();
            totalMinutes += estimateMinutes(entry, item.anime());
            Integer score = entry.getScore();
            if (score != null && score >= 1 && score <= 10) {
                scoreSum += score;
                scoredCount++;
                buckets[score]++;
            }
        }

        BigDecimal meanScore = scoredCount == 0
                ? null
                : BigDecimal.valueOf(scoreSum).divide(BigDecimal.valueOf(scoredCount), 2, RoundingMode.HALF_UP);

        int started = watching + completed + onHold + dropped;
        BigDecimal completionRatePercent = started == 0
                ? null
                : BigDecimal.valueOf((double) completed * 100.0)
                        .divide(BigDecimal.valueOf(started), 2, RoundingMode.HALF_UP);

        List<ScoreBucketView> scoreDistribution = new ArrayList<>(10);
        for (int score = 1; score <= 10; score++) {
            scoreDistribution.add(new ScoreBucketView(score, buckets[score]));
        }

        List<EntryAnime> considered = selectConsideredEntries(safeItems);
        List<GenreStatView> topGenres = computeTopGenres(considered);
        List<StudioStatView> topStudios = computeTopStudios(considered);
        List<FormatStatView> formatBreakdown = computeFormatBreakdown(safeItems);
        List<ReleaseDecadeStatView> releaseYearBreakdown = computeReleaseYearBreakdown(safeItems);

        int totalMinutesInt = (int) Math.min(Integer.MAX_VALUE, totalMinutes);
        return new UserTrackerStatsView(
                safeItems.size(),
                watching,
                completed,
                planning,
                onHold,
                dropped,
                scoredCount,
                episodes,
                totalMinutesInt,
                rewatches,
                meanScore,
                completionRatePercent,
                scoreDistribution,
                topGenres,
                topStudios,
                formatBreakdown,
                releaseYearBreakdown
        );
    }

    /**
     * Estimates minutes watched for a single entry including complete rewatches (RN-047).
     */
    public static int estimateMinutes(AnimeEntry entry, Anime anime) {
        Objects.requireNonNull(entry, "entry must not be null");
        Objects.requireNonNull(anime, "anime must not be null");
        int totalEpisodes = anime.totalEpisodes() != null ? anime.totalEpisodes() : 0;
        long effectiveEpisodes = entry.getEpisodesWatched() + (long) entry.getRewatchCount() * totalEpisodes;
        int referenceDuration = (anime.durationMinutes() != null && anime.durationMinutes() > 0)
                ? anime.durationMinutes()
                : (anime.format() == AnimeFormat.MOVIE ? MOVIE_FALLBACK_MINUTES : DEFAULT_FALLBACK_MINUTES);
        long minutes = effectiveEpisodes * referenceDuration;
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, minutes));
    }

    private static List<EntryAnime> selectConsideredEntries(List<EntryAnime> items) {
        boolean hasStarted = items.stream().anyMatch(item -> item.entry().getStatus() != WatchStatus.PLANNING);
        if (!hasStarted) {
            return items;
        }
        return items.stream()
                .filter(item -> item.entry().getStatus() != WatchStatus.PLANNING)
                .toList();
    }

    private List<GenreStatView> computeTopGenres(List<EntryAnime> considered) {
        Map<String, GenreAccumulator> accumulators = new LinkedHashMap<>();
        for (EntryAnime item : considered) {
            int minutes = estimateMinutes(item.entry(), item.anime());
            Integer score = item.entry().getScore();
            for (String genre : distinct(item.anime().genres())) {
                GenreAccumulator acc = accumulators.computeIfAbsent(genre, GenreAccumulator::new);
                acc.count++;
                acc.minutesWatched += minutes;
                if (score != null) {
                    acc.scoreSum += score;
                    acc.scoredCount++;
                }
            }
        }
        return accumulators.values().stream()
                .sorted(Comparator
                        .comparingInt((GenreAccumulator a) -> a.count).reversed()
                        .thenComparing(Comparator.comparingInt((GenreAccumulator a) -> a.minutesWatched).reversed())
                        .thenComparing((a, b) -> compareNullableMeanDesc(
                                meanOrNull(a.scoreSum, a.scoredCount),
                                meanOrNull(b.scoreSum, b.scoredCount)
                        ))
                        .thenComparing(a -> a.genre))
                .limit(MAX_TOP_GENRES)
                .map(acc -> new GenreStatView(
                        acc.genre,
                        acc.count,
                        acc.minutesWatched,
                        meanOrNull(acc.scoreSum, acc.scoredCount)
                ))
                .toList();
    }

    private List<StudioStatView> computeTopStudios(List<EntryAnime> considered) {
        Map<String, StudioAccumulator> accumulators = new LinkedHashMap<>();
        for (EntryAnime item : considered) {
            Integer score = item.entry().getScore();
            for (String studio : distinct(item.anime().studios())) {
                StudioAccumulator acc = accumulators.computeIfAbsent(studio, StudioAccumulator::new);
                acc.count++;
                if (score != null) {
                    acc.scoreSum += score;
                    acc.scoredCount++;
                }
            }
        }
        return accumulators.values().stream()
                .sorted(Comparator
                        .comparingInt((StudioAccumulator a) -> a.count).reversed()
                        .thenComparing((a, b) -> compareNullableMeanDesc(
                                meanOrNull(a.scoreSum, a.scoredCount),
                                meanOrNull(b.scoreSum, b.scoredCount)
                        ))
                        .thenComparing(a -> a.studio))
                .limit(MAX_TOP_STUDIOS)
                .map(acc -> new StudioStatView(
                        acc.studio,
                        acc.count,
                        meanOrNull(acc.scoreSum, acc.scoredCount)
                ))
                .toList();
    }

    private List<FormatStatView> computeFormatBreakdown(List<EntryAnime> items) {
        Map<AnimeFormat, int[]> byFormat = new LinkedHashMap<>();
        for (EntryAnime item : items) {
            AnimeFormat format = item.anime().format();
            int[] acc = byFormat.computeIfAbsent(format, f -> new int[2]);
            acc[0]++;
            long minutes = acc[1] + (long) estimateMinutes(item.entry(), item.anime());
            acc[1] = (int) Math.min(Integer.MAX_VALUE, minutes);
        }
        return byFormat.entrySet().stream()
                .filter(entry -> entry.getValue()[0] > 0)
                .map(entry -> new FormatStatView(entry.getKey(), entry.getValue()[0], entry.getValue()[1]))
                .sorted(Comparator
                        .comparingInt(FormatStatView::count).reversed()
                        .thenComparingInt(stat -> stat.format().ordinal()))
                .toList();
    }

    private List<ReleaseDecadeStatView> computeReleaseYearBreakdown(List<EntryAnime> items) {
        Map<String, DecadeAccumulator> accumulators = new LinkedHashMap<>();
        for (EntryAnime item : items) {
            Integer year = resolveYear(item.anime());
            if (year == null) {
                continue;
            }
            String label = decadeLabel(year);
            DecadeAccumulator acc = accumulators.computeIfAbsent(label, DecadeAccumulator::new);
            acc.count++;
            Integer score = item.entry().getScore();
            if (score != null) {
                acc.scoreSum += score;
                acc.scoredCount++;
            }
        }
        return accumulators.values().stream()
                .sorted((a, b) -> Integer.compare(decadeRank(b.decade), decadeRank(a.decade)))
                .map(acc -> new ReleaseDecadeStatView(
                        acc.decade,
                        acc.count,
                        meanOrNull(acc.scoreSum, acc.scoredCount)
                ))
                .toList();
    }

    private static Integer resolveYear(Anime anime) {
        if (anime.seasonYear() != null) {
            return anime.seasonYear();
        }
        if (anime.startDate() != null) {
            return anime.startDate().getYear();
        }
        return null;
    }

    private static String decadeLabel(int year) {
        if (year < 1990) {
            return "Classic";
        }
        int decadeStart = (year / 10) * 10;
        return decadeStart + "s";
    }

    private static int decadeRank(String label) {
        if ("Classic".equals(label)) {
            return Integer.MIN_VALUE;
        }
        String digits = label.endsWith("s") ? label.substring(0, label.length() - 1) : label;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException ex) {
            return Integer.MIN_VALUE;
        }
    }

    private static BigDecimal meanOrNull(long scoreSum, int scoredCount) {
        if (scoredCount == 0) {
            return null;
        }
        return BigDecimal.valueOf(scoreSum)
                .divide(BigDecimal.valueOf(scoredCount), 2, RoundingMode.HALF_UP);
    }

    private static int compareNullableMeanDesc(BigDecimal a, BigDecimal b) {
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            return 1;
        }
        if (b == null) {
            return -1;
        }
        return b.compareTo(a);
    }

    private static List<String> distinct(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                unique.add(value);
            }
        }
        return new ArrayList<>(unique);
    }

    private static final class GenreAccumulator {
        private final String genre;
        private int count;
        private int minutesWatched;
        private long scoreSum;
        private int scoredCount;

        private GenreAccumulator(String genre) {
            this.genre = genre;
        }
    }

    private static final class StudioAccumulator {
        private final String studio;
        private int count;
        private long scoreSum;
        private int scoredCount;

        private StudioAccumulator(String studio) {
            this.studio = studio;
        }
    }

    private static final class DecadeAccumulator {
        private final String decade;
        private int count;
        private long scoreSum;
        private int scoredCount;

        private DecadeAccumulator(String decade) {
            this.decade = decade;
        }
    }
}
