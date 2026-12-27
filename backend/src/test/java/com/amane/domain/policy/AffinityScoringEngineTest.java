package com.amane.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.AmaneScoreMetric;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ExplanationLanguage;
import com.amane.domain.policy.AffinityScoringEngine.RatedAnime;
import com.amane.domain.policy.AffinityScoringEngine.ScoredDiscovery;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AffinityScoringEngineTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");
    private final AffinityScoringEngine engine = new AffinityScoringEngine();

    @Test
    void detectsColdStartWhenFewerThanThreeEntriesRatedSevenOrHigher() {
        Anime a1 = anime("A1", List.of("Sci-Fi"), List.of("MAPPA"), "8.50", null);
        Anime a2 = anime("A2", List.of("Action"), List.of("MAPPA"), "8.00", null);
        Anime a3 = anime("A3", List.of("Drama"), List.of("Madhouse"), "7.50", null);

        assertThat(engine.isColdStart(List.of(
                new RatedAnime(a1, 9),
                new RatedAnime(a2, 8),
                new RatedAnime(a3, 6)
        ))).isTrue();

        assertThat(engine.isColdStart(List.of(
                new RatedAnime(a1, 9),
                new RatedAnime(a2, 8),
                new RatedAnime(a3, 7)
        ))).isFalse();
    }

    @Test
    void ranksCandidatesWithHybridQualityStudioDiversificationAndBilingualExplanations() {
        Anime rated1 = anime("Steins;Gate", List.of("Sci-Fi", "Thriller"), List.of("White Fox"), "9.00", null);
        Anime rated2 = anime("Psycho-Pass", List.of("Sci-Fi", "Thriller"), List.of("Production I.G"), "8.40", null);
        Anime rated3 = anime("Jujutsu Kaisen", List.of("Action"), List.of("MAPPA"), "8.60", null);

        Anime alreadyInList = anime("Excluded", List.of("Sci-Fi", "Thriller"), List.of("White Fox"), "9.50", null);
        Anime mappa1 = anime("Mappa 1", List.of("Sci-Fi", "Thriller"), List.of("MAPPA"), "8.50",
                new AmaneScoreMetric(new BigDecimal("9.40"), 25, "REPRESENTATIVE_SAMPLE"));
        Anime mappa2 = anime("Mappa 2", List.of("Sci-Fi", "Thriller"), List.of("MAPPA"), "8.40", null);
        Anime mappa3 = anime("Mappa 3", List.of("Sci-Fi", "Thriller"), List.of("MAPPA"), "8.30", null);
        Anime madhouse = anime("Ergo Proxy", List.of("Sci-Fi", "Thriller"), List.of("Manglobe"), "8.10", null);

        List<RatedAnime> history = List.of(
                new RatedAnime(rated1, 10),
                new RatedAnime(rated2, 9),
                new RatedAnime(rated3, 7)
        );

        List<ScoredDiscovery> rankedEn = engine.rankCandidates(
                history,
                List.of(alreadyInList, mappa1, mappa2, mappa3, madhouse),
                Set.of(alreadyInList.id()),
                10,
                ExplanationLanguage.EN
        );

        assertThat(rankedEn).extracting(d -> d.anime().canonicalTitle())
                .doesNotContain("Excluded");

        // ADR-009: Max 2 consecutive works from MAPPA -> 3rd item is diversified to Manglobe!
        assertThat(rankedEn.get(0).anime().studios()).contains("MAPPA");
        assertThat(rankedEn.get(1).anime().studios()).contains("MAPPA");
        assertThat(rankedEn.get(2).anime().canonicalTitle()).isEqualTo("Ergo Proxy");

        // English natural explanation (RN-037 + ADR-009)
        assertThat(rankedEn.getFirst().explanation())
                .startsWith("Suggested based on your high ratings in")
                .doesNotContain("%");
        assertThat(ExplanationLanguage.fromHeader("en-US,en;q=0.9")).isEqualTo(ExplanationLanguage.EN);
        assertThat(ExplanationLanguage.fromHeader("es-AR")).isEqualTo(ExplanationLanguage.ES);
    }

    private Anime anime(String title, List<String> genres, List<String> studios, String score, AmaneScoreMetric amaneMetric) {
        return new Anime(
                UUID.randomUUID(), title, AnimeFormat.TV, 12, 24, AiringStatus.FINISHED,
                null, null, null, null, new BigDecimal(score), CatalogStatus.LINKED, NOW,
                null, List.of(), genres, studios, null, null, amaneMetric
        );
    }
}
