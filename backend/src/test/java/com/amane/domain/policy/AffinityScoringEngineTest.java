package com.amane.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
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
        Anime a1 = anime("A1", List.of("Sci-Fi"), List.of("MAPPA"), "8.50");
        Anime a2 = anime("A2", List.of("Action"), List.of("MAPPA"), "8.00");
        Anime a3 = anime("A3", List.of("Drama"), List.of("Madhouse"), "7.50");

        assertThat(engine.isColdStart(List.of(
                new RatedAnime(a1, 9),
                new RatedAnime(a2, 8),
                new RatedAnime(a3, 6) // below 7 -> doesn't count
        ))).isTrue();

        assertThat(engine.isColdStart(List.of(
                new RatedAnime(a1, 9),
                new RatedAnime(a2, 8),
                new RatedAnime(a3, 7)
        ))).isFalse();
    }

    @Test
    void ranksCandidatesWithDoubleWeightOnNineAndTenExcludesListAndGeneratesCleanExplanations() {
        Anime rated1 = anime("Steins;Gate", List.of("Sci-Fi", "Thriller"), List.of("White Fox"), "9.00");
        Anime rated2 = anime("Psycho-Pass", List.of("Sci-Fi", "Thriller"), List.of("Production I.G"), "8.40");
        Anime rated3 = anime("Jujutsu Kaisen", List.of("Action"), List.of("MAPPA"), "8.60");

        Anime alreadyInList = anime("Excluded", List.of("Sci-Fi", "Thriller"), List.of("White Fox"), "9.50");
        Anime bestGenreMatch = anime("Ergo Proxy", List.of("Sci-Fi", "Thriller"), List.of("Manglobe"), "8.10");
        Anime studioMatch = anime("Chainsaw Man", List.of("Horror"), List.of("MAPPA"), "8.50");
        Anime unrelated = anime("Slice of Life", List.of("Comedy"), List.of("Kyoto Animation"), "7.00");

        List<RatedAnime> history = List.of(
                new RatedAnime(rated1, 10), // double weight
                new RatedAnime(rated2, 9),  // double weight
                new RatedAnime(rated3, 7)   // single weight
        );

        List<ScoredDiscovery> ranked = engine.rankCandidates(
                history,
                List.of(alreadyInList, unrelated, studioMatch, bestGenreMatch),
                Set.of(alreadyInList.id()),
                10
        );

        // RN-010: excluded anime never appears
        assertThat(ranked).extracting(d -> d.anime().canonicalTitle())
                .doesNotContain("Excluded")
                .startsWith("Ergo Proxy");

        // RN-037: natural explanation without numeric scores or formulas
        assertThat(ranked.getFirst().explanation())
                .contains("Sci-Fi")
                .contains("Thriller")
                .doesNotContain("%")
                .doesNotContain("0.");

        ScoredDiscovery studioResult = ranked.stream()
                .filter(d -> d.anime().canonicalTitle().equals("Chainsaw Man"))
                .findFirst().orElseThrow();
        assertThat(studioResult.explanation()).contains("MAPPA");
    }

    private Anime anime(String title, List<String> genres, List<String> studios, String score) {
        return new Anime(
                UUID.randomUUID(), title, AnimeFormat.TV, 12, 24, AiringStatus.FINISHED,
                null, null, null, null, new BigDecimal(score), CatalogStatus.LINKED, NOW,
                null, List.of(), genres, studios, null, null
        );
    }
}
