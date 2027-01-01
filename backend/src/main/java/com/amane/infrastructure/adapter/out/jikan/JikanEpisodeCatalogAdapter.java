package com.amane.infrastructure.adapter.out.jikan;

import com.amane.domain.model.ExternalEpisodeData;
import com.amane.domain.port.out.AnimeEpisodeCatalogPort;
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
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Jikan REST API v4 outbound adapter for episode metadata with Bucket4j rate limiting
 * (2 req/s + 45 req/min), Resilience4j Retry + CircuitBreaker, pagination and graceful degradation
 * (ADR-012 §2.1, ADR-003).
 */
@Component
@EnableConfigurationProperties(JikanProperties.class)
public class JikanEpisodeCatalogAdapter implements AnimeEpisodeCatalogPort {

    private static final Logger log = LoggerFactory.getLogger(JikanEpisodeCatalogAdapter.class);
    private static final int PER_SECOND_LIMIT = 2;
    private static final int PER_MINUTE_LIMIT = 45;
    private static final BigDecimal MIN_SCORE = new BigDecimal("1.00");
    private static final BigDecimal MAX_SCORE = new BigDecimal("10.00");
    private static final BigDecimal SCORE_MULTIPLIER = new BigDecimal("2.0");

    private final JikanProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final Bucket outboundRateLimiter;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;

    @Autowired
    public JikanEpisodeCatalogAdapter(JikanProperties properties, ObjectMapper objectMapper) {
        this(
                properties,
                objectMapper,
                CircuitBreaker.of("jikanEpisodes", CircuitBreakerConfig.custom()
                        .slidingWindowSize(10)
                        .minimumNumberOfCalls(5)
                        .failureRateThreshold(50.0f)
                        .waitDurationInOpenState(Duration.ofSeconds(60))
                        .permittedNumberOfCallsInHalfOpenState(2)
                        .recordExceptions(JikanException.Transient.class, JikanException.RateLimited.class)
                        .build()),
                Retry.of("jikanEpisodes", RetryConfig.custom()
                        .maxAttempts(2) // 1 initial + 1 retry on transient errors only (ADR-012)
                        .intervalFunction(IntervalFunction.ofExponentialBackoff(Duration.ofMillis(600), 2.0))
                        .retryExceptions(JikanException.Transient.class)
                        .build())
        );
    }

    JikanEpisodeCatalogAdapter(
            JikanProperties properties,
            ObjectMapper objectMapper,
            CircuitBreaker circuitBreaker,
            Retry retry
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.circuitBreaker = circuitBreaker;
        this.retry = retry;

        Duration connectTimeout = properties.getConnectTimeout() == null
                ? Duration.ofSeconds(3)
                : properties.getConnectTimeout();
        Duration readTimeout = properties.getReadTimeout() == null
                ? Duration.ofSeconds(8)
                : properties.getReadTimeout();
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(readTimeout);

        String userAgent = (properties.getUserAgent() == null || properties.getUserAgent().isBlank())
                ? "Amane/2.1 (+https://github.com/amane)"
                : properties.getUserAgent().trim();

        this.restClient = RestClient.builder()
                .baseUrl(normalizeBaseUrl(properties.getBaseUrl()))
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .requestFactory(factory)
                .build();
        this.outboundRateLimiter = Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(PER_SECOND_LIMIT)
                        .refillGreedy(PER_SECOND_LIMIT, Duration.ofSeconds(1))
                        .build())
                .addLimit(Bandwidth.builder()
                        .capacity(PER_MINUTE_LIMIT)
                        .refillGreedy(PER_MINUTE_LIMIT, Duration.ofMinutes(1))
                        .build())
                .build();
    }

    @Override
    public EpisodeFetchResult fetchEpisodesByMalId(String malId) {
        if (malId == null || malId.isBlank()) {
            return new EpisodeFetchResult(List.of(), false);
        }
        String normalizedMalId = malId.trim();
        int numericId;
        try {
            numericId = Integer.parseInt(normalizedMalId);
        } catch (NumberFormatException ex) {
            return new EpisodeFetchResult(List.of(), false);
        }
        if (numericId <= 0) {
            return new EpisodeFetchResult(List.of(), false);
        }

        List<ExternalEpisodeData> episodes = new ArrayList<>();
        int maxPages = Math.max(1, properties.getMaxPages());
        int page = 1;
        boolean hasNextPage = true;
        try {
            while (hasNextPage && page <= maxPages) {
                if (!acquireRateLimitPermit()) {
                    log.warn("Local outbound Jikan rate limit exceeded for malId={} at page={}; returning {} partial episodes",
                            normalizedMalId, page, episodes.size());
                    return new EpisodeFetchResult(List.copyOf(episodes), true);
                }
                String body = executeRequest(normalizedMalId, page);
                JsonNode root = parseJson(body);
                JsonNode data = root.path("data");
                if (data.isArray()) {
                    for (JsonNode node : data) {
                        mapEpisode(node).ifPresent(episodes::add);
                    }
                }
                hasNextPage = root.path("pagination").path("has_next_page").asBoolean(false);
                page++;
            }
            return new EpisodeFetchResult(List.copyOf(episodes), false);
        } catch (JikanException.NotFound ex) {
            return new EpisodeFetchResult(List.copyOf(episodes), false);
        } catch (RuntimeException ex) {
            log.warn("Jikan episode fetch degraded for malId={} at page={}: {}",
                    normalizedMalId, page, ex.getMessage());
            return new EpisodeFetchResult(List.copyOf(episodes), true);
        }
    }

    private boolean acquireRateLimitPermit() {
        Duration maxWait = properties.getRateLimitMaxWait();
        if (maxWait == null || maxWait.isZero() || maxWait.isNegative()) {
            return outboundRateLimiter.tryConsume(1);
        }
        try {
            return outboundRateLimiter.asBlocking().tryConsume(1, maxWait);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static String normalizeBaseUrl(String rawBaseUrl) {
        if (rawBaseUrl == null || rawBaseUrl.isBlank()) {
            return "https://api.tenrai.org/v1";
        }
        String trimmed = rawBaseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private String executeRequest(String malId, int page) {
        Supplier<String> call = () -> performRequest(malId, page);
        Supplier<String> withCircuitBreaker = CircuitBreaker.decorateSupplier(circuitBreaker, call);
        Supplier<String> withRetry = Retry.decorateSupplier(retry, withCircuitBreaker);
        return withRetry.get();
    }

    private String performRequest(String malId, int page) {
        try {
            return restClient.get()
                    .uri("/anime/{malId}/episodes?page={page}", malId, page)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(String.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new JikanException.NotFound("Jikan returned 404 for malId=" + malId);
        } catch (HttpClientErrorException.TooManyRequests ex) {
            throw new JikanException.RateLimited("Jikan HTTP 429 Too Many Requests");
        } catch (HttpServerErrorException ex) {
            throw new JikanException.Transient("Jikan HTTP " + ex.getStatusCode().value(), ex);
        } catch (ResourceAccessException ex) {
            throw new JikanException.Transient("Jikan network/timeout error", ex);
        } catch (HttpClientErrorException ex) {
            throw new JikanException.ClientError(
                    ex.getStatusCode().value(),
                    "Jikan HTTP client error " + ex.getStatusCode().value(),
                    ex
            );
        } catch (RestClientException ex) {
            throw new JikanException.Transient("Jikan client I/O error", ex);
        }
    }

    private JsonNode parseJson(String body) {
        try {
            return objectMapper.readTree(body == null ? "{}" : body);
        } catch (IOException ex) {
            throw new JikanException.Transient("Failed to parse Jikan response", ex);
        }
    }

    private Optional<ExternalEpisodeData> mapEpisode(JsonNode node) {
        int episodeNumber = node.path("mal_id").asInt(0);
        if (episodeNumber <= 0) {
            return Optional.empty();
        }
        return Optional.of(new ExternalEpisodeData(
                episodeNumber,
                textOrNull(node, "title"),
                textOrNull(node, "title_romanji"),
                parseAiredDate(node.path("aired")),
                node.path("filler").asBoolean(false),
                node.path("recap").asBoolean(false),
                normalizeScore(node.path("score"))
        ));
    }

    private String textOrNull(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull() || !value.isTextual()) {
            return null;
        }
        String text = value.asText();
        return text.isBlank() ? null : text;
    }

    private LocalDate parseAiredDate(JsonNode airedNode) {
        if (airedNode == null || !airedNode.isTextual()) {
            return null;
        }
        String raw = airedNode.asText();
        if (raw.length() < 10) {
            return null;
        }
        try {
            return LocalDate.parse(raw.substring(0, 10));
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private BigDecimal normalizeScore(JsonNode scoreNode) {
        if (scoreNode == null || scoreNode.isMissingNode() || scoreNode.isNull() || !scoreNode.isNumber()) {
            return null;
        }
        double raw = scoreNode.asDouble();
        if (raw <= 0.0) {
            return null;
        }
        BigDecimal normalized = BigDecimal.valueOf(raw)
                .multiply(SCORE_MULTIPLIER)
                .setScale(2, RoundingMode.HALF_UP);
        if (normalized.compareTo(MIN_SCORE) < 0) {
            return MIN_SCORE;
        }
        if (normalized.compareTo(MAX_SCORE) > 0) {
            return MAX_SCORE;
        }
        return normalized;
    }
}
