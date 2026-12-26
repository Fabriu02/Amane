package com.amane.infrastructure.adapter.in.web.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Technical anti-spam Bucket4j rate limiter: max 15 req/min per authenticated userId on
 * POST /api/v1/friendships and POST /api/v1/recommendations (RN-034, ADR-007 §2.4).
 */
public class SocialRateLimitFilter extends OncePerRequestFilter {

    public static final int MAX_REQUESTS_PER_MINUTE = 15;

    private final ProblemDetailSecurityHandler securityHandler;
    private final int requestsPerMinute;
    private final Cache<UUID, Bucket> buckets;

    public SocialRateLimitFilter(ProblemDetailSecurityHandler securityHandler) {
        this(securityHandler, MAX_REQUESTS_PER_MINUTE);
    }

    public SocialRateLimitFilter(ProblemDetailSecurityHandler securityHandler, int requestsPerMinute) {
        this.securityHandler = securityHandler;
        this.requestsPerMinute = requestsPerMinute;
        this.buckets = Caffeine.newBuilder()
                .expireAfterAccess(Duration.ofMinutes(10))
                .maximumSize(10_000)
                .build();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!isRateLimitedEndpoint(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        Object attr = request.getAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE);
        if (!(attr instanceof AuthenticatedUser user)) {
            filterChain.doFilter(request, response);
            return;
        }

        Bucket bucket = buckets.get(user.userId(), id -> createBucket());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (!probe.isConsumed()) {
            long retryAfter = Math.max(1L, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1);
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter));
            securityHandler.writeProblem(
                    request,
                    response,
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too Many Requests",
                    "RATE_LIMIT_EXCEEDED",
                    "Technical rate limit of " + requestsPerMinute + " requests per minute exceeded (RN-034)."
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isRateLimitedEndpoint(HttpServletRequest request) {
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return false;
        }
        String path = request.getRequestURI();
        return "/api/v1/friendships".equals(path) || "/api/v1/recommendations".equals(path);
    }

    private Bucket createBucket() {
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(requestsPerMinute)
                        .refillGreedy(requestsPerMinute, Duration.ofMinutes(1))
                        .build())
                .build();
    }
}
