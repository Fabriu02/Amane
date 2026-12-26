package com.amane.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;

class CacheConfigTest {

    @Test
    void configuresBoundedSearchAndTrendingSeasonCaches() {
        CacheConfig config = new CacheConfig();
        CacheManager manager = config.cacheManager();

        assertThat(manager.getCacheNames()).containsExactlyInAnyOrder(
                CacheConfig.ANIME_SEARCH_CACHE,
                CacheConfig.TRENDING_SEASON_CACHE
        );
    }
}
