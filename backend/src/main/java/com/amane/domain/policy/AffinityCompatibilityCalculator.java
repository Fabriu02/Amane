package com.amane.domain.policy;

import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.policy.ProfileAnalyticsCalculator.EntryAnime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure deterministic taste compatibility policy between two users' hydrated tracker lists
 * (F-PRF-003, RN-047, ADR-013 §2.3).
 */
public class AffinityCompatibilityCalculator {

    private static final double GENRE_WEIGHT_BASE = 1.0;
    private static final double GENRE_WEIGHT_GOOD = 1.5;
    private static final double GENRE_WEIGHT_FAVORITE = 2.0;
    private static final double GENRE_WEIGHT_DISLIKED = 0.3;
    private static final double GENRE_COSINE_WEIGHT = 0.70;
    private static final double ANIME_JACCARD_WEIGHT = 0.30;

    public record CompatibilityResult(Integer compatibilityPercent, int sharedAnimesCount) {
    }

    public CompatibilityResult calculate(List<EntryAnime> viewerEntries, List<EntryAnime> ownerEntries) {
        List<EntryAnime> viewer = selectConsideredEntries(viewerEntries);
        List<EntryAnime> owner = selectConsideredEntries(ownerEntries);

        Set<UUID> viewerIds = new HashSet<>();
        for (EntryAnime item : viewer) {
            viewerIds.add(item.anime().id());
        }
        Set<UUID> ownerIds = new HashSet<>();
        for (EntryAnime item : owner) {
            ownerIds.add(item.anime().id());
        }
        int sharedAnimesCount = 0;
        for (UUID id : viewerIds) {
            if (ownerIds.contains(id)) {
                sharedAnimesCount++;
            }
        }

        if (viewer.isEmpty() || owner.isEmpty()) {
            return new CompatibilityResult(null, 0);
        }

        double genreCosine = cosineSimilarity(
                buildGenreVector(viewer),
                buildGenreVector(owner)
        );
        int unionCount = unionSize(viewerIds, ownerIds);
        double animeJaccard = unionCount == 0 ? 0.0 : (double) sharedAnimesCount / unionCount;

        if (genreCosine == 0.0 && sharedAnimesCount == 0) {
            return new CompatibilityResult(null, 0);
        }

        double tasteOverlap = GENRE_COSINE_WEIGHT * genreCosine + ANIME_JACCARD_WEIGHT * animeJaccard;

        Map<UUID, Integer> ownerScores = new HashMap<>();
        for (EntryAnime item : owner) {
            Integer score = item.entry().getScore();
            if (score != null) {
                ownerScores.put(item.anime().id(), score);
            }
        }
        double scoreSimilaritySum = 0.0;
        int bothScoredCount = 0;
        for (EntryAnime item : viewer) {
            Integer viewerScore = item.entry().getScore();
            if (viewerScore == null) {
                continue;
            }
            Integer ownerScore = ownerScores.get(item.anime().id());
            if (ownerScore == null) {
                continue;
            }
            scoreSimilaritySum += 1.0 - (Math.abs(viewerScore - ownerScore) / 9.0);
            bothScoredCount++;
        }
        double scoreSimilarity = bothScoredCount == 0 ? 0.0 : scoreSimilaritySum / bothScoredCount;

        double raw;
        if (bothScoredCount >= 2) {
            raw = (0.70 * scoreSimilarity + 0.30 * tasteOverlap) * 100.0;
        } else {
            raw = tasteOverlap * 100.0;
        }
        int percent = (int) Math.max(0L, Math.min(100L, Math.round(raw)));
        return new CompatibilityResult(percent, sharedAnimesCount);
    }

    /**
     * Excludes PLANNING-only entries when the user already has started works,
     * or evaluates the full list when only PLANNING exists (ADR-013 §2.3).
     */
    private List<EntryAnime> selectConsideredEntries(List<EntryAnime> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        boolean hasStarted = items.stream().anyMatch(item -> item.entry().getStatus() != WatchStatus.PLANNING);
        if (!hasStarted) {
            return items;
        }
        return items.stream()
                .filter(item -> item.entry().getStatus() != WatchStatus.PLANNING)
                .toList();
    }

    private Map<String, Double> buildGenreVector(List<EntryAnime> items) {
        Map<String, Double> vector = new HashMap<>();
        for (EntryAnime item : items) {
            double weight = entryWeight(item.entry());
            Set<String> genres = new LinkedHashSet<>();
            for (String genre : item.anime().genres()) {
                if (genre != null && !genre.isBlank()) {
                    genres.add(genre);
                }
            }
            for (String genre : genres) {
                vector.merge(genre, weight, Double::sum);
            }
        }
        return vector;
    }

    private double entryWeight(AnimeEntry entry) {
        if (entry.getStatus() == WatchStatus.DROPPED) {
            return GENRE_WEIGHT_DISLIKED;
        }
        Integer score = entry.getScore();
        if (score == null || entry.getStatus() == WatchStatus.PLANNING) {
            return GENRE_WEIGHT_BASE;
        }
        if (score >= 9) {
            return GENRE_WEIGHT_FAVORITE;
        }
        if (score >= 7) {
            return GENRE_WEIGHT_GOOD;
        }
        if (score <= 4) {
            return GENRE_WEIGHT_DISLIKED;
        }
        return GENRE_WEIGHT_BASE;
    }

    private double cosineSimilarity(Map<String, Double> a, Map<String, Double> b) {
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (Map.Entry<String, Double> entry : a.entrySet()) {
            double valueA = entry.getValue();
            normA += valueA * valueA;
            Double valueB = b.get(entry.getKey());
            if (valueB != null) {
                dot += valueA * valueB;
            }
        }
        for (double valueB : b.values()) {
            normB += valueB * valueB;
        }
        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        double cosine = dot / (Math.sqrt(normA) * Math.sqrt(normB));
        if (cosine < 0.0) {
            return 0.0;
        }
        return Math.min(1.0, cosine);
    }

    private int unionSize(Set<UUID> a, Set<UUID> b) {
        Set<UUID> union = new HashSet<>(a);
        union.addAll(b);
        return union.size();
    }
}
