package com.amane.domain.policy;

import com.amane.domain.model.Anime;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure domain affinity scoring engine (F-REC-001, RN-010, RN-036..038).
 * Weights: 60% genre affinity, 25% studio affinity, 15% global catalog score.
 * Scores >= 7 feed the positive preference vector; scores 9 and 10 receive double weight.
 */
public class AffinityScoringEngine {

    public static final int MIN_POSITIVE_ENTRIES = 3;
    public static final int MIN_POSITIVE_SCORE = 7;
    public static final int DOUBLE_WEIGHT_SCORE = 9;

    private static final double GENRE_WEIGHT = 0.60;
    private static final double STUDIO_WEIGHT = 0.25;
    private static final double QUALITY_WEIGHT = 0.15;

    /**
     * Checks whether the user has enough rated entries (>= 3 with score >= 7) to exit cold start (RN-038).
     */
    public boolean isColdStart(List<RatedAnime> ratedEntries) {
        if (ratedEntries == null) {
            return true;
        }
        long positiveCount = ratedEntries.stream()
                .filter(e -> e.score() != null && e.score() >= MIN_POSITIVE_SCORE)
                .count();
        return positiveCount < MIN_POSITIVE_ENTRIES;
    }

    /**
     * Scores and ranks unseen candidate animes with clean natural-language explanations (RN-010, RN-036..037).
     */
    public List<ScoredDiscovery> rankCandidates(
            List<RatedAnime> userRatedEntries,
            List<Anime> candidates,
            Set<UUID> excludedAnimeIds,
            int limit
    ) {
        if (candidates == null || candidates.isEmpty() || limit <= 0) {
            return List.of();
        }

        Map<String, Double> genreWeights = new HashMap<>();
        Map<String, Double> studioWeights = new HashMap<>();
        double maxGenreWeight = 0.0;
        double maxStudioWeight = 0.0;

        for (RatedAnime entry : userRatedEntries) {
            if (entry.score() == null || entry.score() < MIN_POSITIVE_SCORE) {
                continue;
            }
            double multiplier = entry.score() >= DOUBLE_WEIGHT_SCORE ? 2.0 : 1.0;
            for (String genre : entry.anime().genres()) {
                double updated = genreWeights.merge(genre, multiplier, Double::sum);
                if (updated > maxGenreWeight) {
                    maxGenreWeight = updated;
                }
            }
            for (String studio : entry.anime().studios()) {
                double updated = studioWeights.merge(studio, multiplier, Double::sum);
                if (updated > maxStudioWeight) {
                    maxStudioWeight = updated;
                }
            }
        }

        List<ScoredDiscovery> scored = new ArrayList<>();
        for (Anime candidate : candidates) {
            if (excludedAnimeIds != null && excludedAnimeIds.contains(candidate.id())) {
                continue; // RN-010: strict exclusion of any anime already in user's list
            }
            ScoredDiscovery item = scoreCandidate(candidate, genreWeights, maxGenreWeight, studioWeights, maxStudioWeight);
            scored.add(item);
        }

        return scored.stream()
                .sorted(Comparator.comparingDouble(ScoredDiscovery::score).reversed()
                        .thenComparing(d -> d.anime().canonicalTitle()))
                .limit(limit)
                .toList();
    }

    private ScoredDiscovery scoreCandidate(
            Anime candidate,
            Map<String, Double> genreWeights,
            double maxGenreWeight,
            Map<String, Double> studioWeights,
            double maxStudioWeight
    ) {
        List<String> matchedGenres = candidate.genres().stream()
                .filter(genreWeights::containsKey)
                .sorted(Comparator.comparingDouble((String g) -> genreWeights.get(g)).reversed())
                .toList();

        double genreScore = 0.0;
        if (!matchedGenres.isEmpty() && maxGenreWeight > 0.0 && !candidate.genres().isEmpty()) {
            double sum = matchedGenres.stream()
                    .mapToDouble(g -> genreWeights.get(g) / maxGenreWeight)
                    .sum();
            genreScore = sum / candidate.genres().size();
        }

        List<String> matchedStudios = candidate.studios().stream()
                .filter(studioWeights::containsKey)
                .sorted(Comparator.comparingDouble((String s) -> studioWeights.get(s)).reversed())
                .toList();

        double studioScore = 0.0;
        if (!matchedStudios.isEmpty() && maxStudioWeight > 0.0) {
            studioScore = studioWeights.get(matchedStudios.getFirst()) / maxStudioWeight;
        }

        BigDecimal globalScore = candidate.globalScore();
        double qualityScore = globalScore == null ? 0.5 : Math.min(1.0, Math.max(0.0, globalScore.doubleValue() / 10.0));

        double genreContribution = GENRE_WEIGHT * genreScore;
        double studioContribution = STUDIO_WEIGHT * studioScore;
        double totalScore = genreContribution + studioContribution + (QUALITY_WEIGHT * qualityScore);

        String explanation = buildNaturalExplanation(matchedGenres, matchedStudios, genreContribution, studioContribution);
        return new ScoredDiscovery(candidate, totalScore, explanation);
    }

    /**
     * Generates a concise, natural Spanish explanation without technical jargon or numeric scores (RN-037).
     */
    private String buildNaturalExplanation(
            List<String> matchedGenres,
            List<String> matchedStudios,
            double genreContribution,
            double studioContribution
    ) {
        if (!matchedStudios.isEmpty() && studioContribution >= genreContribution) {
            return "Sugerido por tu preferencia hacia el estudio " + matchedStudios.getFirst();
        }
        if (matchedGenres.size() >= 2) {
            return "Sugerido por tus altas valoraciones en " + matchedGenres.get(0) + " y " + matchedGenres.get(1);
        }
        if (matchedGenres.size() == 1) {
            return "Sugerido por tus altas valoraciones en " + matchedGenres.getFirst();
        }
        if (!matchedStudios.isEmpty()) {
            return "Sugerido por tu preferencia hacia el estudio " + matchedStudios.getFirst();
        }
        return "Sugerido por su destacada valoración en la comunidad";
    }

    public record RatedAnime(Anime anime, Integer score) {
    }

    public record ScoredDiscovery(Anime anime, double score, String explanation) {
    }
}
