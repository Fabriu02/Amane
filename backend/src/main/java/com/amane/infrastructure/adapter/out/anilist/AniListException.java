package com.amane.infrastructure.adapter.out.anilist;

/**
 * Exception hierarchy for AniList HTTP/GraphQL errors so Resilience4j distinguishes
 * retryable transient failures (5xx/network) from non-retryable 429/4xx (ADR-003).
 */
public class AniListException extends RuntimeException {

    public AniListException(String message) {
        super(message);
    }

    public AniListException(String message, Throwable cause) {
        super(message, cause);
    }

    /** Retryable transient failure (network I/O, timeout, HTTP 5xx). */
    public static class Transient extends AniListException {
        public Transient(String message) {
            super(message);
        }

        public Transient(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Non-retryable HTTP 429 rate-limit response (must respect Retry-After). */
    public static class RateLimited extends AniListException {
        private final long retryAfterSeconds;

        public RateLimited(String message, long retryAfterSeconds) {
            super(message);
            this.retryAfterSeconds = retryAfterSeconds;
        }

        public long getRetryAfterSeconds() {
            return retryAfterSeconds;
        }
    }
}
