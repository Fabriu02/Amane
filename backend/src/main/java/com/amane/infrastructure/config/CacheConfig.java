package com.amane.infrastructure.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.List;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Bounded L1 Caffeine caches for single-instance deployment (ADR-003).
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String ANIME_SEARCH_CACHE = "animeSearchCache";
    public static final String TRENDING_SEASON_CACHE = "trendingSeasonCache";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCache searchCache = new CaffeineCache(
                ANIME_SEARCH_CACHE,
                Caffeine.newBuilder()
                        .expireAfterWrite(Duration.ofMinutes(15))
                        .maximumSize(2_000)
                        .recordStats()
                        .build()
        );
        CaffeineCache trendingSeasonCache = new CaffeineCache(
                TRENDING_SEASON_CACHE,
                Caffeine.newBuilder()
                        .expireAfterWrite(Duration.ofHours(1))
                        .maximumSize(50)
                        .recordStats()
                        .build()
        );

        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(List.of(searchCache, trendingSeasonCache));
        manager.initializeCaches();
        return manager;
    }
}
