package com.amane.infrastructure.adapter.out.jikan;

/**
 * Exception hierarchy for Jikan HTTP errors so Resilience4j distinguishes
 * retryable transient failures (5xx/network) from non-retryable 429/4xx (ADR-012, ADR-003).
 */
public class JikanException extends RuntimeException {

    public JikanException(String message) {
        super(message);
    }

    public JikanException(String message, Throwable cause) {
        super(message, cause);
    }

    /** Retryable transient failure (network I/O, timeout, HTTP 5xx). */
    public static class Transient extends JikanException {
        public Transient(String message) {
            super(message);
        }

        public Transient(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Non-retryable HTTP 429 rate-limit response. */
    public static class RateLimited extends JikanException {
        public RateLimited(String message) {
            super(message);
        }
    }

    /** Empty-but-valid HTTP 404 (no episodes registered for this MAL id). */
    public static class NotFound extends JikanException {
        public NotFound(String message) {
            super(message);
        }
    }

    /** Non-retryable 4xx client error other than 404/429. */
    public static class ClientError extends JikanException {
        private final int statusCode;

        public ClientError(int statusCode, String message, Throwable cause) {
            super(message, cause);
            this.statusCode = statusCode;
        }

        public int getStatusCode() {
            return statusCode;
        }
    }
}
