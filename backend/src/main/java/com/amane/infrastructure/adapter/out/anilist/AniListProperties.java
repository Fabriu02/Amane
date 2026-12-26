package com.amane.infrastructure.adapter.out.anilist;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for AniList GraphQL API v2 integration (ADR-001, ADR-003).
 */
@ConfigurationProperties(prefix = "amane.catalog.anilist")
public class AniListProperties {

    private String baseUrl = "https://graphql.anilist.co";
    private int rateLimitPerMinute = 25;
    private int connectTimeoutMs = 3000;
    private int readTimeoutMs = 5000;

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public int getRateLimitPerMinute() {
        return rateLimitPerMinute;
    }

    public void setRateLimitPerMinute(int rateLimitPerMinute) {
        this.rateLimitPerMinute = rateLimitPerMinute;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }
}
