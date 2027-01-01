package com.amane.infrastructure.adapter.out.jikan;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import com.amane.domain.model.ExternalEpisodeData;
import com.amane.domain.port.out.AnimeEpisodeCatalogPort.EpisodeFetchResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * WireMock tests for JikanEpisodeCatalogAdapter covering pagination, score normalization,
 * 404, transient retries, 429 non-retry, malformed payloads and circuit breaker opening
 * (T-040, ADR-012 §2.1).
 */
class JikanEpisodeCatalogAdapterTest {

    @RegisterExtension
    static WireMockExtension wireMock = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private JikanProperties properties;
    private CircuitBreaker circuitBreaker;
    private Retry retry;
    private JikanEpisodeCatalogAdapter adapter;

    @BeforeEach
    void setUp() {
        wireMock.resetAll();
        properties = new JikanProperties();
        properties.setBaseUrl(wireMock.baseUrl());
        properties.setConnectTimeout(Duration.ofMillis(500));
        properties.setReadTimeout(Duration.ofMillis(500));
        properties.setMaxPages(15);
        circuitBreaker = CircuitBreaker.of("testJikanCb", CircuitBreakerConfig.custom()
                .slidingWindowSize(2)
                .minimumNumberOfCalls(2)
                .failureRateThreshold(50.0f)
                .waitDurationInOpenState(Duration.ofSeconds(60))
                .build());
        retry = Retry.of("testJikanRetry", RetryConfig.custom()
                .maxAttempts(2)
                .intervalFunction(IntervalFunction.of(Duration.ofMillis(10)))
                .retryExceptions(JikanException.Transient.class)
                .build());
        adapter = new JikanEpisodeCatalogAdapter(properties, new ObjectMapper(), circuitBreaker, retry);
    }

    @Test
    void mapsEpisodesAcrossPagesAndNormalizesScoresAndDates() {
        wireMock.stubFor(get(urlEqualTo("/anime/52991/episodes?page=1"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "pagination": { "last_visible_page": 2, "has_next_page": true },
                                  "data": [
                                    {
                                      "mal_id": 1,
                                      "title": "The Journey's End",
                                      "title_romanji": "Tabiji no Owari",
                                      "aired": "2023-09-29T23:00:00+00:00",
                                      "filler": false,
                                      "recap": false,
                                      "score": 4.25
                                    },
                                    {
                                      "mal_id": 0,
                                      "title": "Ignored invalid number"
                                    },
                                    {
                                      "mal_id": 2,
                                      "title": "   ",
                                      "aired": "short",
                                      "filler": true,
                                      "recap": true,
                                      "score": 0
                                    }
                                  ]
                                }
                                """)));
        wireMock.stubFor(get(urlEqualTo("/anime/52991/episodes?page=2"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "pagination": { "last_visible_page": 2, "has_next_page": false },
                                  "data": [
                                    {
                                      "mal_id": 3,
                                      "title": "Extreme Score",
                                      "aired": "2023-10-06",
                                      "filler": false,
                                      "recap": false,
                                      "score": 6.5
                                    },
                                    {
                                      "mal_id": 4,
                                      "title": "Low Score",
                                      "aired": "2023-10-13",
                                      "score": 0.1
                                    }
                                  ]
                                }
                                """)));

        EpisodeFetchResult result = adapter.fetchEpisodesByMalId("52991");

        assertThat(result.degraded()).isFalse();
        assertThat(result.episodes()).hasSize(4);
        ExternalEpisodeData first = result.episodes().get(0);
        assertThat(first.episodeNumber()).isEqualTo(1);
        assertThat(first.title()).isEqualTo("The Journey's End");
        assertThat(first.romanjiTitle()).isEqualTo("Tabiji no Owari");
        assertThat(first.airedDate()).isEqualTo(LocalDate.of(2023, 9, 29));
        assertThat(first.externalScore()).isEqualByComparingTo("8.50");
        assertThat(first.filler()).isFalse();
        assertThat(first.recap()).isFalse();

        ExternalEpisodeData second = result.episodes().get(1);
        assertThat(second.episodeNumber()).isEqualTo(2);
        assertThat(second.title()).isNull();
        assertThat(second.airedDate()).isNull();
        assertThat(second.externalScore()).isNull();
        assertThat(second.filler()).isTrue();
        assertThat(second.recap()).isTrue();

        ExternalEpisodeData third = result.episodes().get(2);
        assertThat(third.episodeNumber()).isEqualTo(3);
        assertThat(third.externalScore()).isEqualByComparingTo("10.00");

        ExternalEpisodeData fourth = result.episodes().get(3);
        assertThat(fourth.episodeNumber()).isEqualTo(4);
        assertThat(fourth.externalScore()).isEqualByComparingTo("1.00");

        wireMock.verify(1, getRequestedFor(urlEqualTo("/anime/52991/episodes?page=1")));
        wireMock.verify(1, getRequestedFor(urlEqualTo("/anime/52991/episodes?page=2")));
    }

    @Test
    void respectsMaxPagesCapEvenWhenHasNextPageIsTrue() {
        properties.setMaxPages(1);
        wireMock.stubFor(get(urlEqualTo("/anime/52991/episodes?page=1"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "pagination": { "has_next_page": true },
                                  "data": [{ "mal_id": 1, "title": "Ep 1", "score": "not-a-number" }]
                                }
                                """)));

        EpisodeFetchResult result = adapter.fetchEpisodesByMalId("52991");

        assertThat(result.degraded()).isFalse();
        assertThat(result.episodes()).hasSize(1);
        assertThat(result.episodes().getFirst().externalScore()).isNull();
        wireMock.verify(1, getRequestedFor(urlEqualTo("/anime/52991/episodes?page=1")));
    }

    @Test
    void maps404ToEmptyNonDegradedList() {
        wireMock.stubFor(get(urlEqualTo("/anime/99999/episodes?page=1"))
                .willReturn(aResponse().withStatus(404)));

        EpisodeFetchResult result = adapter.fetchEpisodesByMalId("99999");

        assertThat(result.degraded()).isFalse();
        assertThat(result.episodes()).isEmpty();
    }

    @Test
    void retriesTransient500OnceThenDegrades() {
        wireMock.stubFor(get(urlEqualTo("/anime/52991/episodes?page=1"))
                .willReturn(aResponse().withStatus(500)));

        EpisodeFetchResult result = adapter.fetchEpisodesByMalId("52991");

        assertThat(result.degraded()).isTrue();
        assertThat(result.episodes()).isEmpty();
        wireMock.verify(2, getRequestedFor(urlEqualTo("/anime/52991/episodes?page=1")));
    }

    @Test
    void doesNotRetry429AndDegrades() {
        wireMock.stubFor(get(urlEqualTo("/anime/52991/episodes?page=1"))
                .willReturn(aResponse().withStatus(429)));

        EpisodeFetchResult result = adapter.fetchEpisodesByMalId("52991");

        assertThat(result.degraded()).isTrue();
        wireMock.verify(1, getRequestedFor(urlEqualTo("/anime/52991/episodes?page=1")));
    }

    @Test
    void doesNotRetry400ClientErrorAndDegrades() {
        wireMock.stubFor(get(urlEqualTo("/anime/52991/episodes?page=1"))
                .willReturn(aResponse().withStatus(400)));

        EpisodeFetchResult result = adapter.fetchEpisodesByMalId("52991");

        assertThat(result.degraded()).isTrue();
        wireMock.verify(1, getRequestedFor(urlEqualTo("/anime/52991/episodes?page=1")));
    }

    @Test
    void degradesWhenMalformedJsonReturned() {
        wireMock.stubFor(get(urlEqualTo("/anime/52991/episodes?page=1"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{not-valid-json")));

        EpisodeFetchResult result = adapter.fetchEpisodesByMalId("52991");

        assertThat(result.degraded()).isTrue();
        assertThat(result.episodes()).isEmpty();
    }

    @Test
    void degradesOnConnectionResetNetworkFault() {
        wireMock.stubFor(get(urlEqualTo("/anime/52991/episodes?page=1"))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        EpisodeFetchResult result = adapter.fetchEpisodesByMalId("52991");

        assertThat(result.degraded()).isTrue();
        assertThat(result.episodes()).isEmpty();
    }

    @Test
    void opensCircuitBreakerAfterFailureThresholdAndShortCircuitsFollowingCalls() {
        wireMock.stubFor(get(urlEqualTo("/anime/52991/episodes?page=1"))
                .willReturn(aResponse().withStatus(503)));

        EpisodeFetchResult first = adapter.fetchEpisodesByMalId("52991");
        EpisodeFetchResult second = adapter.fetchEpisodesByMalId("52991");

        assertThat(first.degraded()).isTrue();
        assertThat(second.degraded()).isTrue();
        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        // Only the first call reached the HTTP layer (2 attempts); the second was short-circuited.
        wireMock.verify(2, getRequestedFor(urlEqualTo("/anime/52991/episodes?page=1")));
    }

    @Test
    void pacesMultiPageRequestsBeyondTwoPagesPerSecondAndPreservesV4PrefixAndUserAgent() {
        JikanProperties v4Props = new JikanProperties();
        v4Props.setBaseUrl(wireMock.baseUrl() + "/v4/");
        v4Props.setConnectTimeout(Duration.ofMillis(500));
        v4Props.setReadTimeout(Duration.ofMillis(1000));
        v4Props.setRateLimitMaxWait(Duration.ofMillis(1500));
        v4Props.setUserAgent("Amane/2.1-test");
        JikanEpisodeCatalogAdapter v4Adapter = new JikanEpisodeCatalogAdapter(
                v4Props, new ObjectMapper(), circuitBreaker, retry);

        for (int p = 1; p <= 3; p++) {
            boolean hasNext = p < 3;
            wireMock.stubFor(get(urlEqualTo("/v4/anime/21/episodes?page=" + p))
                    .withHeader("User-Agent", containing("Amane/2.1-test"))
                    .willReturn(aResponse()
                            .withStatus(200)
                            .withHeader("Content-Type", "application/json")
                            .withBody("""
                                    {
                                      "pagination": { "has_next_page": %s },
                                      "data": [{ "mal_id": %d, "title": "Ep %d", "score": 4.5 }]
                                    }
                                    """.formatted(hasNext, p, p))));
        }

        EpisodeFetchResult result = v4Adapter.fetchEpisodesByMalId("21");

        assertThat(result.degraded()).isFalse();
        assertThat(result.episodes()).hasSize(3);
        wireMock.verify(1, getRequestedFor(urlEqualTo("/v4/anime/21/episodes?page=1")));
        wireMock.verify(1, getRequestedFor(urlEqualTo("/v4/anime/21/episodes?page=2")));
        wireMock.verify(1, getRequestedFor(urlEqualTo("/v4/anime/21/episodes?page=3")));
    }

    @Test
    void preservesAlreadyFetchedPagesWhenLaterPageHitsRateLimitOrError() {
        properties.setRateLimitMaxWait(Duration.ZERO);
        for (int p = 1; p <= 3; p++) {
            wireMock.stubFor(get(urlEqualTo("/anime/1735/episodes?page=" + p))
                    .willReturn(aResponse()
                            .withStatus(200)
                            .withHeader("Content-Type", "application/json")
                            .withBody("""
                                    {
                                      "pagination": { "has_next_page": true },
                                      "data": [{ "mal_id": %d, "title": "Shippuden %d", "score": 4.0 }]
                                    }
                                    """.formatted(p, p))));
        }

        EpisodeFetchResult result = adapter.fetchEpisodesByMalId("1735");

        assertThat(result.degraded()).isTrue();
        assertThat(result.episodes()).hasSize(2);
        assertThat(result.episodes().get(0).episodeNumber()).isEqualTo(1);
        assertThat(result.episodes().get(1).episodeNumber()).isEqualTo(2);
    }

    @Test
    void ignoresBlankOrInvalidMalIdsWithoutCallingExternalApi() {
        assertThat(new JikanProperties().getBaseUrl()).isEqualTo("https://api.tenrai.org/v1");
        assertThat(adapter.fetchEpisodesByMalId(null).degraded()).isFalse();
        assertThat(adapter.fetchEpisodesByMalId("   ").episodes()).isEmpty();
        assertThat(adapter.fetchEpisodesByMalId("abc").episodes()).isEmpty();
        assertThat(adapter.fetchEpisodesByMalId("0").episodes()).isEmpty();
        wireMock.verify(0, getRequestedFor(urlEqualTo("/anime/abc/episodes?page=1")));
    }
}
