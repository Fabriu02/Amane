package com.amane.infrastructure.adapter.out.anilist;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.RelationType;
import com.amane.domain.model.SeasonalSort;
import com.amane.domain.port.out.AnimeCatalogPort.ExternalSearchPage;
import com.amane.domain.port.out.ClockPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * Verifies AniListCatalogAdapter with WireMock for 200, 429 (no retry), 503 (retries),
 * timeouts, rate-limit headers, and canonical format/status mapping (T-014, T-017).
 */
class AniListCatalogAdapterWireMockTest {

    private static final Instant NOW = Instant.parse("2026-12-26T22:00:00Z");

    @RegisterExtension
    static WireMockExtension wireMock = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private AniListCatalogAdapter adapter;

    @BeforeEach
    void setUp() {
        wireMock.resetAll();
        AniListProperties props = new AniListProperties();
        props.setBaseUrl(wireMock.baseUrl());
        props.setRateLimitPerMinute(25);
        props.setConnectTimeoutMs(500);
        props.setReadTimeoutMs(500);

        ClockPort clock = () -> NOW;
        CircuitBreaker cb = CircuitBreaker.of("testCb", CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50.0f)
                .waitDurationInOpenState(Duration.ofSeconds(60))
                .build());
        Retry retry = Retry.of("testRetry", RetryConfig.custom()
                .maxAttempts(3)
                .waitDuration(Duration.ofMillis(10))
                .retryExceptions(AniListException.Transient.class)
                .build());
        adapter = new AniListCatalogAdapter(props, new ObjectMapper(), clock, cb, retry);
    }

    @Test
    void searchMapsCanonicalFormatsStatusPartialDatesRelationsAndTracksRateLimitHeader() {
        wireMock.stubFor(post(urlEqualTo("/"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withHeader("X-RateLimit-Remaining", "4")
                        .withBody("""
                                {
                                  "data": {
                                    "Page": {
                                      "pageInfo": { "total": 2, "lastPage": 1 },
                                      "media": [
                                        {
                                          "id": 154587,
                                          "idMal": 52991,
                                          "isAdult": false,
                                          "format": "TV_SHORT",
                                          "status": "RELEASING",
                                          "episodes": null,
                                          "duration": 24,
                                          "season": "FALL",
                                          "seasonYear": 2023,
                                          "startDate": { "year": 2023, "month": 9, "day": 29 },
                                          "averageScore": 91,
                                          "coverImage": { "extraLarge": "https://img/frieren.jpg" },
                                          "title": { "romaji": "Sousou no Frieren", "english": "Frieren", "native": "葬送のフリーレン" },
                                          "synonyms": ["Frieren: Beyond Journey's End"],
                                          "genres": ["Adventure", "Fantasy"],
                                          "studios": { "edges": [{ "isMain": true, "node": { "name": "Madhouse" } }] },
                                          "relations": {
                                            "edges": [
                                              {
                                                "relationType": "SEQUEL",
                                                "node": {
                                                  "id": 182255,
                                                  "idMal": 59978,
                                                  "type": "ANIME",
                                                  "isAdult": false,
                                                  "format": "TV",
                                                  "status": "NOT_YET_RELEASED",
                                                  "episodes": 24,
                                                  "season": "WINTER",
                                                  "seasonYear": 2026,
                                                  "averageScore": 88,
                                                  "coverImage": { "extraLarge": "https://img/frieren-s2.jpg" },
                                                  "title": { "romaji": "Sousou no Frieren 2nd Season", "english": "Frieren Season 2" }
                                                }
                                              },
                                              {
                                                "relationType": "SIDE_STORY",
                                                "node": {
                                                  "id": 999998,
                                                  "type": "ANIME",
                                                  "isAdult": true,
                                                  "format": "OVA",
                                                  "status": "FINISHED",
                                                  "title": { "romaji": "Adult Filtered Relation" }
                                                }
                                              }
                                            ]
                                          }
                                        },
                                        {
                                          "id": 999999,
                                          "isAdult": false,
                                          "format": "MUSIC",
                                          "status": "FINISHED",
                                          "title": { "romaji": "Filtered Music Video" }
                                        }
                                      ]
                                    }
                                  }
                                }
                                """)));

        ExternalSearchPage page = adapter.search("Frieren", AnimeFormat.TV, "Fantasy", 0, 20);

        assertThat(page.items()).hasSize(1); // MUSIC filtered out (ADR-001)
        ExternalAnimeData item = page.items().getFirst();
        assertThat(item.anilistId()).isEqualTo("154587");
        assertThat(item.malId()).isEqualTo("52991");
        assertThat(item.format()).isEqualTo(AnimeFormat.TV);
        assertThat(item.airingStatus()).isEqualTo(AiringStatus.AIRING);
        assertThat(item.totalEpisodes()).isNull();
        assertThat(item.startDate()).isEqualTo(LocalDate.of(2023, 9, 29));
        assertThat(item.globalScore()).isEqualByComparingTo(new BigDecimal("9.10"));
        assertThat(item.studios()).containsExactly("Madhouse");
        assertThat(item.relations()).hasSize(1);
        ExternalAnimeData.ExternalAnimeRelation rel = item.relations().getFirst();
        assertThat(rel.relationType()).isEqualTo(RelationType.SEQUEL);
        assertThat(rel.coverImageUrl()).isEqualTo("https://img/frieren-s2.jpg");
        assertThat(rel.totalEpisodes()).isEqualTo(24);
        assertThat(rel.season()).isEqualTo(AnimeSeason.WINTER);
        assertThat(rel.seasonYear()).isEqualTo(2026);
        assertThat(rel.globalScore()).isEqualByComparingTo(new BigDecimal("8.80"));
        assertThat(rel.titles()).hasSize(2);

        // X-RateLimit-Remaining=4 <= 5 pauses background sync (ADR-003)
        assertThat(adapter.getLastRateLimitRemaining()).isEqualTo(4);
        assertThat(adapter.shouldPauseBackgroundSync()).isTrue();
    }

    @Test
    void doesNotRetryOnHttp429AndActivatesCooldown() {
        wireMock.stubFor(post(urlEqualTo("/"))
                .willReturn(aResponse()
                        .withStatus(429)
                        .withHeader("Retry-After", "45")));

        assertThatThrownBy(() -> adapter.fetchTrending(20))
                .isInstanceOf(AniListException.RateLimited.class)
                .hasFieldOrPropertyWithValue("retryAfterSeconds", 45L);

        // Strictly 1 request — zero retries on 429 (ADR-003)
        wireMock.verify(1, postRequestedFor(urlEqualTo("/")));
        assertThat(adapter.shouldPauseBackgroundSync()).isTrue();
    }

    @Test
    void retriesTwiceOnHttp503BeforeFailing() {
        wireMock.stubFor(post(urlEqualTo("/"))
                .willReturn(aResponse().withStatus(503)));

        assertThatThrownBy(() -> adapter.fetchSeasonal(AnimeSeason.WINTER, 2026, SeasonalSort.SCORE, 20))
                .isInstanceOf(AniListException.Transient.class);

        // 1 initial + 2 retries = 3 requests (ADR-003)
        wireMock.verify(3, postRequestedFor(urlEqualTo("/")));
    }

    @Test
    void retriesOnReadTimeout() {
        wireMock.stubFor(post(urlEqualTo("/"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withFixedDelay(800)
                        .withBody("{\"data\":{}}")));

        assertThatThrownBy(() -> adapter.fetchByExternalId("154587"))
                .isInstanceOf(AniListException.Transient.class);

        wireMock.verify(3, postRequestedFor(urlEqualTo("/")));
    }

    @Test
    void fetchByExternalIdReturnsEmptyForNonNumericIdAndParsesValidResponse() {
        assertThat(adapter.fetchByExternalId("not-a-number")).isEmpty();

        wireMock.stubFor(post(urlEqualTo("/"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "data": {
                                    "Media": {
                                      "id": 9253,
                                      "idMal": 9253,
                                      "isAdult": false,
                                      "format": "TV",
                                      "status": "FINISHED",
                                      "episodes": 24,
                                      "duration": 24,
                                      "season": "SPRING",
                                      "seasonYear": 2011,
                                      "startDate": { "year": 2011, "month": 4, "day": null },
                                      "averageScore": 89,
                                      "title": { "romaji": "Steins;Gate" },
                                      "genres": ["Sci-Fi", "Thriller"],
                                      "studios": { "edges": [] },
                                      "relations": { "edges": [] }
                                    }
                                  }
                                }
                                """)));

        Optional<ExternalAnimeData> result = adapter.fetchByExternalId("9253");
        assertThat(result).isPresent();
        assertThat(result.get().canonicalTitle()).isEqualTo("Steins;Gate");
        assertThat(result.get().startDate()).isNull(); // partial date -> null (ADR-004)
        assertThat(List.of("Sci-Fi", "Thriller")).isEqualTo(result.get().genres());
    }

    @Test
    void fetchByMalIdsIgnoresEmptyAndNonNumericInputsWithoutHttpCalls() {
        assertThat(adapter.fetchByMalIds(null)).isEmpty();
        assertThat(adapter.fetchByMalIds(List.of())).isEmpty();
        assertThat(adapter.fetchByMalIds(List.of("abc", "-3", "0", "  "))).isEmpty();

        wireMock.verify(0, postRequestedFor(urlEqualTo("/")));
    }

    @Test
    void fetchByMalIdsSplits120IdsIntoThreeBatchesOfAtMost50AndMapsMedia() throws Exception {
        wireMock.stubFor(post(urlEqualTo("/"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "data": {
                                    "Page": {
                                      "media": [
                                        {
                                          "id": 9253,
                                          "idMal": 9253,
                                          "isAdult": false,
                                          "format": "TV",
                                          "status": "FINISHED",
                                          "episodes": 24,
                                          "duration": 24,
                                          "season": "SPRING",
                                          "seasonYear": 2011,
                                          "startDate": { "year": 2011, "month": 4, "day": null },
                                          "averageScore": 89,
                                          "title": { "romaji": "Steins;Gate" },
                                          "genres": ["Sci-Fi"],
                                          "studios": { "edges": [] },
                                          "relations": { "edges": [] }
                                        }
                                      ]
                                    }
                                  }
                                }
                                """)));

        List<String> ids = new ArrayList<>();
        for (int i = 1; i <= 120; i++) {
            ids.add(String.valueOf(i));
        }
        ids.add("1"); // duplicated ID must be deduplicated
        ids.add("not-a-number");

        List<ExternalAnimeData> result = adapter.fetchByMalIds(ids);

        assertThat(result).isNotEmpty();
        assertThat(result.getFirst().canonicalTitle()).isEqualTo("Steins;Gate");
        assertThat(result.getFirst().malId()).isEqualTo("9253");

        List<com.github.tomakehurst.wiremock.verification.LoggedRequest> requests =
                wireMock.getAllServeEvents().stream().map(event -> event.getRequest()).toList();
        assertThat(requests).hasSize(3);

        ObjectMapper mapper = new ObjectMapper();
        List<Integer> batchSizes = new ArrayList<>();
        Set<Integer> requestedIds = new LinkedHashSet<>();
        for (var request : requests) {
            JsonNode body = mapper.readTree(request.getBodyAsString());
            assertThat(body.path("query").asText()).contains("idMal_in");
            JsonNode malIds = body.path("variables").path("malIds");
            batchSizes.add(malIds.size());
            for (JsonNode idNode : malIds) {
                requestedIds.add(idNode.asInt());
            }
        }
        assertThat(batchSizes).containsExactlyInAnyOrder(50, 50, 20);
        assertThat(requestedIds).hasSize(120);
    }
}
