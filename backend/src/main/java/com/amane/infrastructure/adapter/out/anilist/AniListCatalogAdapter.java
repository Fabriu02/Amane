package com.amane.infrastructure.adapter.out.anilist;

import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.SeasonalSort;
import com.amane.domain.port.out.AnimeCatalogPort;
import com.amane.domain.port.out.ClockPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * AniList GraphQL API v2 outbound adapter with Bucket4j 25 req/min rate limiting,
 * header-based quota awareness, and Resilience4j Retry + CircuitBreaker (ADR-001, ADR-003, ADR-004).
 */
@Component
@EnableConfigurationProperties(AniListProperties.class)
public class AniListCatalogAdapter implements AnimeCatalogPort {

    private static final Logger log = LoggerFactory.getLogger(AniListCatalogAdapter.class);
    private static final int BACKGROUND_PAUSE_THRESHOLD = 5;

    private static final List<String> ALL_CANONICAL_FORMATS = List.of(
            "TV", "TV_SHORT", "MOVIE", "OVA", "ONA", "SPECIAL"
    );

    private static final String MEDIA_FIELDS = """
            id
            idMal
            isAdult
            format
            status
            episodes
            duration
            season
            seasonYear
            startDate { year month day }
            averageScore
            coverImage { extraLarge large }
            title { romaji english native }
            synonyms
            genres
            studios { edges { isMain node { name } } }
            relations {
              edges {
                relationType
                node {
                  id
                  idMal
                  type
                  isAdult
                  format
                  status
                  episodes
                  season
                  seasonYear
                  averageScore
                  coverImage { extraLarge large }
                  title { romaji english native }
                }
              }
            }
            """;

    private static final String SEARCH_QUERY = """
            query ($search: String, $formats: [MediaFormat], $genre: String, $page: Int, $perPage: Int) {
              Page(page: $page, perPage: $perPage) {
                pageInfo { total lastPage }
                media(type: ANIME, isAdult: false, search: $search, format_in: $formats, genre: $genre, sort: [SEARCH_MATCH, POPULARITY_DESC]) {
                  """ + MEDIA_FIELDS + """
                }
              }
            }
            """;

    private static final String BY_ID_QUERY = """
            query ($id: Int!) {
              Media(id: $id, type: ANIME, isAdult: false) {
                """ + MEDIA_FIELDS + """
              }
            }
            """;

    private static final String BY_MAL_IDS_QUERY = """
            query ($malIds: [Int], $formats: [MediaFormat], $perPage: Int) {
              Page(page: 1, perPage: $perPage) {
                media(idMal_in: $malIds, type: ANIME, isAdult: false, format_in: $formats) {
                  """ + MEDIA_FIELDS + """
                }
              }
            }
            """;

    private static final int MAL_ID_BATCH_SIZE = 50;

    private static final String TRENDING_QUERY = """
            query ($formats: [MediaFormat], $perPage: Int) {
              Page(page: 1, perPage: $perPage) {
                media(type: ANIME, isAdult: false, format_in: $formats, sort: [TRENDING_DESC, POPULARITY_DESC]) {
                  """ + MEDIA_FIELDS + """
                }
              }
            }
            """;

    private static final String SEASONAL_QUERY = """
            query ($season: MediaSeason, $seasonYear: Int, $formats: [MediaFormat], $sort: [MediaSort], $perPage: Int) {
              Page(page: 1, perPage: $perPage) {
                media(type: ANIME, isAdult: false, season: $season, seasonYear: $seasonYear, format_in: $formats, sort: $sort) {
                  """ + MEDIA_FIELDS + """
                }
              }
            }
            """;

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final ClockPort clockPort;
    private final AniListResponseMapper mapper;
    private final Bucket outboundRateLimiter;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;

    private final AtomicInteger lastRateLimitRemaining = new AtomicInteger(90);
    private final AtomicReference<Instant> rateLimitBlockedUntil = new AtomicReference<>(Instant.EPOCH);

    @Autowired
    public AniListCatalogAdapter(
            AniListProperties properties,
            ObjectMapper objectMapper,
            ClockPort clockPort
    ) {
        this(
                properties,
                objectMapper,
                clockPort,
                CircuitBreaker.of("anilistCatalog", CircuitBreakerConfig.custom()
                        .slidingWindowSize(10)
                        .minimumNumberOfCalls(5)
                        .failureRateThreshold(50.0f)
                        .waitDurationInOpenState(Duration.ofSeconds(60))
                        .permittedNumberOfCallsInHalfOpenState(2)
                        .recordExceptions(AniListException.Transient.class, AniListException.RateLimited.class)
                        .build()),
                Retry.of("anilistCatalog", RetryConfig.custom()
                        .maxAttempts(3) // 1 initial + 2 retries (ADR-003)
                        .intervalFunction(IntervalFunction.ofExponentialRandomBackoff(Duration.ofMillis(500), 3.0))
                        .retryExceptions(AniListException.Transient.class) // Never retry 429 or 4xx (ADR-003)
                        .build())
        );
    }

    AniListCatalogAdapter(
            AniListProperties properties,
            ObjectMapper objectMapper,
            ClockPort clockPort,
            CircuitBreaker circuitBreaker,
            Retry retry
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()));
        factory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMs()));

        this.restClient = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(factory)
                .build();
        this.objectMapper = objectMapper;
        this.clockPort = clockPort;
        this.mapper = new AniListResponseMapper();
        this.outboundRateLimiter = Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(Math.max(1, properties.getRateLimitPerMinute()))
                        .refillGreedy(Math.max(1, properties.getRateLimitPerMinute()), Duration.ofMinutes(1))
                        .build())
                .build();
        this.circuitBreaker = circuitBreaker;
        this.retry = retry;
    }

    @Override
    public ExternalSearchPage search(String query, AnimeFormat format, String genre, int page, int size) {
        Map<String, Object> variables = new HashMap<>();
        if (query != null && !query.isBlank()) {
            variables.put("search", query.trim());
        }
        variables.put("formats", mapOutboundFormats(format));
        if (genre != null && !genre.isBlank()) {
            variables.put("genre", genre.trim());
        }
        variables.put("page", page + 1); // AniList pages are 1-based
        variables.put("perPage", size);

        JsonNode data = executeGraphQl(SEARCH_QUERY, variables);
        JsonNode pageNode = data.path("Page");
        List<ExternalAnimeData> items = mapMediaList(pageNode.path("media"));
        long total = pageNode.path("pageInfo").path("total").asLong(items.size());
        int lastPage = pageNode.path("pageInfo").path("lastPage").asInt(items.isEmpty() ? 0 : 1);
        return new ExternalSearchPage(items, total, lastPage);
    }

    @Override
    public Optional<ExternalAnimeData> fetchByExternalId(String anilistId) {
        int numericId;
        try {
            numericId = Integer.parseInt(anilistId);
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
        JsonNode data = executeGraphQl(BY_ID_QUERY, Map.of("id", numericId));
        return mapper.mapMedia(data.path("Media"));
    }

    @Override
    public List<ExternalAnimeData> fetchByMalIds(Collection<String> malIds) {
        if (malIds == null || malIds.isEmpty()) {
            return List.of();
        }
        Set<Integer> normalizedIds = new LinkedHashSet<>();
        for (String raw : malIds) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            try {
                int parsed = Integer.parseInt(raw.trim());
                if (parsed > 0) {
                    normalizedIds.add(parsed);
                }
            } catch (NumberFormatException ignored) {
                // Ignore non-numeric MAL IDs (ADR-011)
            }
        }
        if (normalizedIds.isEmpty()) {
            return List.of();
        }

        List<Integer> ids = new ArrayList<>(normalizedIds);
        List<ExternalAnimeData> result = new ArrayList<>();
        for (int start = 0; start < ids.size(); start += MAL_ID_BATCH_SIZE) {
            int end = Math.min(start + MAL_ID_BATCH_SIZE, ids.size());
            List<Integer> batch = ids.subList(start, end);
            Map<String, Object> variables = Map.of(
                    "malIds", List.copyOf(batch),
                    "formats", ALL_CANONICAL_FORMATS,
                    "perPage", MAL_ID_BATCH_SIZE
            );
            JsonNode data = executeGraphQl(BY_MAL_IDS_QUERY, variables);
            result.addAll(mapMediaList(data.path("Page").path("media")));
        }
        return result;
    }

    @Override
    public List<ExternalAnimeData> fetchTrending(int limit) {
        Map<String, Object> variables = Map.of(
                "formats", ALL_CANONICAL_FORMATS,
                "perPage", limit
        );
        JsonNode data = executeGraphQl(TRENDING_QUERY, variables);
        return mapMediaList(data.path("Page").path("media"));
    }

    @Override
    public List<ExternalAnimeData> fetchSeasonal(AnimeSeason season, int seasonYear, SeasonalSort sort, int limit) {
        List<String> sortOrder = sort == SeasonalSort.SCORE
                ? List.of("SCORE_DESC", "POPULARITY_DESC")
                : List.of("POPULARITY_DESC", "SCORE_DESC");
        Map<String, Object> variables = Map.of(
                "season", season.name(),
                "seasonYear", seasonYear,
                "formats", ALL_CANONICAL_FORMATS,
                "sort", sortOrder,
                "perPage", limit
        );
        JsonNode data = executeGraphQl(SEASONAL_QUERY, variables);
        return mapMediaList(data.path("Page").path("media"));
    }

    @Override
    public boolean shouldPauseBackgroundSync() {
        return lastRateLimitRemaining.get() <= BACKGROUND_PAUSE_THRESHOLD
                || clockPort.nowUtc().isBefore(rateLimitBlockedUntil.get());
    }

    public int getLastRateLimitRemaining() {
        return lastRateLimitRemaining.get();
    }

    private JsonNode executeGraphQl(String query, Map<String, Object> variables) {
        Supplier<JsonNode> call = () -> performSingleCall(query, variables);
        Supplier<JsonNode> withCircuitBreaker = CircuitBreaker.decorateSupplier(circuitBreaker, call);
        Supplier<JsonNode> withRetry = Retry.decorateSupplier(retry, withCircuitBreaker);
        return withRetry.get();
    }

    private JsonNode performSingleCall(String query, Map<String, Object> variables) {
        Instant now = clockPort.nowUtc();
        Instant blockedUntil = rateLimitBlockedUntil.get();
        if (now.isBefore(blockedUntil)) {
            long seconds = Math.max(1, Duration.between(now, blockedUntil).toSeconds());
            throw new AniListException.RateLimited("AniList rate limit cooldown active", seconds);
        }
        if (!outboundRateLimiter.tryConsume(1)) {
            throw new AniListException.RateLimited("Local outbound AniList rate limit (25 req/min) exceeded", 5);
        }

        Map<String, Object> body = Map.of("query", query, "variables", variables);
        try {
            ResponseEntity<String> response = restClient.post()
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toEntity(String.class);

            updateRateLimitHeaders(response.getHeaders());
            JsonNode root = objectMapper.readTree(response.getBody());
            if (root.has("errors") && root.path("errors").isArray() && !root.path("errors").isEmpty()) {
                String msg = root.path("errors").get(0).path("message").asText("GraphQL error");
                throw new AniListException("AniList GraphQL error: " + msg);
            }
            return root.path("data");
        } catch (HttpClientErrorException.TooManyRequests ex) {
            long retryAfter = parseRetryAfter(ex.getResponseHeaders());
            lastRateLimitRemaining.set(0);
            rateLimitBlockedUntil.set(clockPort.nowUtc().plusSeconds(retryAfter));
            log.warn("AniList returned HTTP 429; pausing calls for {}s", retryAfter);
            throw new AniListException.RateLimited("AniList HTTP 429 Too Many Requests", retryAfter);
        } catch (HttpServerErrorException ex) {
            throw new AniListException.Transient("AniList HTTP " + ex.getStatusCode().value(), ex);
        } catch (ResourceAccessException ex) {
            throw new AniListException.Transient("AniList network/timeout error", ex);
        } catch (HttpClientErrorException ex) {
            throw new AniListException("AniList HTTP client error " + ex.getStatusCode().value(), ex);
        } catch (RestClientException ex) {
            throw new AniListException.Transient("AniList client I/O error", ex);
        } catch (IOException ex) {
            throw new AniListException.Transient("Failed to parse AniList response", ex);
        }
    }

    private void updateRateLimitHeaders(HttpHeaders headers) {
        if (headers == null) {
            return;
        }
        String remaining = headers.getFirst("X-RateLimit-Remaining");
        if (remaining != null) {
            try {
                lastRateLimitRemaining.set(Integer.parseInt(remaining.trim()));
            } catch (NumberFormatException ignored) {
                // ignore malformed header
            }
        }
    }

    private long parseRetryAfter(HttpHeaders headers) {
        if (headers == null) {
            return 60L;
        }
        String retryAfter = headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (retryAfter != null) {
            try {
                return Math.max(1L, Long.parseLong(retryAfter.trim()));
            } catch (NumberFormatException ignored) {
                return 60L;
            }
        }
        return 60L;
    }

    private List<String> mapOutboundFormats(AnimeFormat format) {
        if (format == null) {
            return ALL_CANONICAL_FORMATS;
        }
        return switch (format) {
            case TV -> List.of("TV", "TV_SHORT");
            case MOVIE -> List.of("MOVIE");
            case OVA -> List.of("OVA");
            case ONA -> List.of("ONA");
            case SPECIAL -> List.of("SPECIAL");
        };
    }

    private List<ExternalAnimeData> mapMediaList(JsonNode mediaArray) {
        if (mediaArray == null || !mediaArray.isArray()) {
            return List.of();
        }
        List<ExternalAnimeData> result = new ArrayList<>();
        for (JsonNode media : mediaArray) {
            mapper.mapMedia(media).ifPresent(result::add);
        }
        return result;
    }
}
