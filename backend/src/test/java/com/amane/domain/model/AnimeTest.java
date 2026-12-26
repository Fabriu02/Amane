package com.amane.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AnimeTest {

    private static final Instant SYNCED = Instant.parse("2026-12-26T12:00:00Z");

    @Test
    void airingStatusDefinesExpectedL2FreshnessTtls() {
        assertThat(AiringStatus.AIRING.syncTtl()).isEqualTo(Duration.ofHours(6));
        assertThat(AiringStatus.NOT_YET_AIRED.syncTtl()).isEqualTo(Duration.ofHours(24));
        assertThat(AiringStatus.FINISHED.syncTtl()).isEqualTo(Duration.ofDays(7));
    }

    @Test
    void isStaleRespectsTtlByStatusAndNeverStalesUnlinkedAnimes() {
        Anime airing = sampleAnime(AiringStatus.AIRING, CatalogStatus.LINKED);
        assertThat(airing.isStale(SYNCED.plus(Duration.ofHours(5)))).isFalse();
        assertThat(airing.isStale(SYNCED.plus(Duration.ofHours(6)).plusSeconds(1))).isTrue();

        Anime finished = sampleAnime(AiringStatus.FINISHED, CatalogStatus.LINKED);
        assertThat(finished.isStale(SYNCED.plus(Duration.ofDays(6)))).isFalse();
        assertThat(finished.isStale(SYNCED.plus(Duration.ofDays(7)).plusSeconds(1))).isTrue();

        Anime unlinked = sampleAnime(AiringStatus.AIRING, CatalogStatus.UNLINKED);
        assertThat(unlinked.isStale(SYNCED.plus(Duration.ofDays(365)))).isFalse();
    }

    private Anime sampleAnime(AiringStatus status, CatalogStatus catalogStatus) {
        return new Anime(
                UUID.randomUUID(),
                "Sousou no Frieren",
                AnimeFormat.TV,
                28,
                24,
                status,
                AnimeSeason.FALL,
                2023,
                LocalDate.of(2023, 9, 29),
                "https://cdn.anilist.co/frieren.jpg",
                new BigDecimal("9.10"),
                catalogStatus,
                SYNCED,
                new ExternalIds("154587", "52991"),
                List.of(new AnimeTitle("Sousou no Frieren", TitleType.ROMAJI, "ja-Latn")),
                List.of("Adventure", "Fantasy"),
                List.of("Madhouse"),
                null,
                null
        );
    }
}
