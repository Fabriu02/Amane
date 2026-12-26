package com.amane.domain.exception;

/**
 * Thrown when daily/pending anti-spam quotas or technical rate limits are exceeded (HTTP 429 — ADR-006, RN-032..034).
 */
public class QuotaExceededException extends AmaneDomainException {

    private final long retryAfterSeconds;

    public QuotaExceededException(String errorCode, String message, long retryAfterSeconds) {
        super(errorCode, message);
        if (retryAfterSeconds < 1) {
            throw new IllegalArgumentException("retryAfterSeconds must be >= 1");
        }
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
