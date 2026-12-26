package com.amane.domain.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AmaneDomainExceptionTest {

    @Test
    void preservesErrorCodeAndMessageAcrossAllDomainFamilies() {
        assertThat(new ResourceNotFoundException("ANIME_NOT_FOUND", "Anime not found"))
                .hasMessage("Anime not found")
                .extracting(AmaneDomainException::getErrorCode)
                .isEqualTo("ANIME_NOT_FOUND");

        assertThat(new ConflictException("DUPLICATE_ANIME_ENTRY", "Already in list"))
                .extracting(AmaneDomainException::getErrorCode)
                .isEqualTo("DUPLICATE_ANIME_ENTRY");

        assertThat(new DomainRuleViolationException("REWATCH_NOT_ALLOWED", "Cannot rewatch airing anime"))
                .extracting(AmaneDomainException::getErrorCode)
                .isEqualTo("REWATCH_NOT_ALLOWED");

        assertThat(new AccessDeniedDomainException("LIST_PRIVATE", "List is private"))
                .extracting(AmaneDomainException::getErrorCode)
                .isEqualTo("LIST_PRIVATE");

        QuotaExceededException quota = new QuotaExceededException("RATE_LIMIT_EXCEEDED", "Slow down", 60);
        assertThat(quota.getErrorCode()).isEqualTo("RATE_LIMIT_EXCEEDED");
        assertThat(quota.getRetryAfterSeconds()).isEqualTo(60);
    }

    @Test
    void rejectsInvalidConstructorArguments() {
        assertThatThrownBy(() -> new ConflictException("   ", "msg"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConflictException(null, "msg"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ConflictException("CODE", null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new QuotaExceededException("RATE_LIMIT", "msg", 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
