package com.amane.domain.policy;

import com.amane.domain.model.AmaneScoreMetric;
import com.amane.domain.model.Anime;
import com.amane.domain.model.ExplanationLanguage;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure domain affinity scoring engine (F-REC-001, RN-010, RN-036..038, ADR-009).
 * Weights: 60% genre affinity, 25% studio affinity, 15% hybrid community quality
 * (Amane Bayesian score when representative >= 10 votes, fallback global catalog score).
 * Supports ES/EN explanations and max 2 consecutive items from the same studio.
 */
public class AffinityScoringEngine {

    public static final int MIN_POSITIVE_ENTRIES = 3;
    public static final int MIN_POSITIVE_SCORE = 7;
    public static final int DOUBLE_WEIGHT_SCORE = 9;
    public static final int MAX_CONSECUTIVE_SAME_STUDIO = 2;

    private static final double GENRE_WEIGHT = 0.60;
    private static final double STUDIO_WEIGHT = 0.25;
    private static final double QUALITY_WEIGHT = 0.15;

    public boolean isColdStart(List<RatedAnime> ratedEntries) {
        if (ratedEntries == null) {
            return true;
        }
        long positiveCount = ratedEntries.stream()
                .filter(e -> e.score() != null && e.score() >= MIN_POSITIVE_SCORE)
                .count();
        return positiveCount < MIN_POSITIVE_ENTRIES;
    }

    public List<ScoredDiscovery> rankCandidates(
            List<RatedAnime> userRatedEntries,
            List<Anime> candidates,
            Set<UUID> excludedAnimeIds,
            int limit
    ) {
        return rankCandidates(userRatedEntries, candidates, excludedAnimeIds, limit, ExplanationLanguage.ES);
    }

    public List<ScoredDiscovery> rankCandidates(
            List<RatedAnime> userRatedEntries,
            List<Anime> candidates,
            Set<UUID> excludedAnimeIds,
            int limit,
            ExplanationLanguage language
    ) {
        if (candidates == null || candidates.isEmpty() || limit <= 0) {
            return List.of();
        }
        ExplanationLanguage lang = language == null ? ExplanationLanguage.ES : language;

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
                continue; // RN-010
            }
            scored.add(scoreCandidate(candidate, genreWeights, maxGenreWeight, studioWeights, maxStudioWeight, lang));
        }

        List<ScoredDiscovery> sorted = scored.stream()
                .sorted(Comparator.comparingDouble(ScoredDiscovery::score).reversed()
                        .thenComparing(d -> d.anime().canonicalTitle()))
                .toList();

        return diversifyByStudio(sorted, limit);
    }

    public static String coldStartExplanation(ExplanationLanguage language) {
        return language == ExplanationLanguage.EN
                ? "Featured seasonal trend to help calibrate your personal preferences"
                : "Tendencia destacada de la temporada para ayudarte a calibrar tus preferencias";
    }

    private List<ScoredDiscovery> diversifyByStudio(List<ScoredDiscovery> sorted, int limit) {
        List<ScoredDiscovery> pool = new ArrayList<>(sorted);
        List<ScoredDiscovery> result = new ArrayList<>(Math.min(limit, pool.size()));

        while (!pool.isEmpty() && result.size() < limit) {
            int chosenIndex = 0;
            if (result.size() >= MAX_CONSECUTIVE_SAME_STUDIO) {
                String prev1 = primaryStudio(result.get(result.size() - 1));
                String prev2 = primaryStudio(result.get(result.size() - 2));
                if (prev1 != null && prev1.equals(prev2)) {
                    for (int i = 0; i < pool.size(); i++) {
                        if (!prev1.equals(primaryStudio(pool.get(i)))) {
                            chosenIndex = i;
                            break;
                        }
                    }
                }
            }
            result.add(pool.remove(chosenIndex));
        }
        return result;
    }

    private String primaryStudio(ScoredDiscovery item) {
        return item.anime().studios().isEmpty() ? null : item.anime().studios().getFirst();
    }

    private ScoredDiscovery scoreCandidate(
            Anime candidate,
            Map<String, Double> genreWeights,
            double maxGenreWeight,
            Map<String, Double> studioWeights,
            double maxStudioWeight,
            ExplanationLanguage lang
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

        // ADR-009: prefer representative Amane Bayesian score (>= 10 votes), fallback globalScore
        AmaneScoreMetric amaneMetric = candidate.amaneMetric();
        BigDecimal effectiveScore = amaneMetric != null && amaneMetric.isRepresentative()
                ? amaneMetric.amaneScore()
                : candidate.globalScore();
        double qualityScore = effectiveScore == null
                ? 0.5
                : Math.min(1.0, Math.max(0.0, effectiveScore.doubleValue() / 10.0));

        double genreContribution = GENRE_WEIGHT * genreScore;
        double studioContribution = STUDIO_WEIGHT * studioScore;
        double totalScore = genreContribution + studioContribution + (QUALITY_WEIGHT * qualityScore);

        String explanation = buildNaturalExplanation(
                matchedGenres, matchedStudios, genreContribution, studioContribution, lang
        );
        return new ScoredDiscovery(candidate, totalScore, explanation);
    }

    private String buildNaturalExplanation(
            List<String> matchedGenres,
            List<String> matchedStudios,
            double genreContribution,
            double studioContribution,
            ExplanationLanguage lang
    ) {
        boolean en = lang == ExplanationLanguage.EN;
        if (!matchedStudios.isEmpty() && studioContribution >= genreContribution) {
            return en
                    ? "Suggested because of your affinity for studio " + matchedStudios.getFirst()
                    : "Sugerido por tu preferencia hacia el estudio " + matchedStudios.getFirst();
        }
        if (matchedGenres.size() >= 2) {
            return en
                    ? "Suggested based on your high ratings in " + matchedGenres.get(0) + " and " + matchedGenres.get(1)
                    : "Sugerido por tus altas valoraciones en " + matchedGenres.get(0) + " y " + matchedGenres.get(1);
        }
        if (matchedGenres.size() == 1) {
            return en
                    ? "Suggested based on your high ratings in " + matchedGenres.getFirst()
                    : "Sugerido por tus altas valoraciones en " + matchedGenres.getFirst();
        }
        if (!matchedStudios.isEmpty()) {
            return en
                    ? "Suggested because of your affinity for studio " + matchedStudios.getFirst()
                    : "Sugerido por tu preferencia hacia el estudio " + matchedStudios.getFirst();
        }
        return en
                ? "Suggested for its strong community reception"
                : "Sugerido por su destacada valoración en la comunidad";
    }

    public record RatedAnime(Anime anime, Integer score) {
    }

    public record ScoredDiscovery(Anime anime, double score, String explanation) {
    }
}
