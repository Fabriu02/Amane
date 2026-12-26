package com.amane.infrastructure.adapter.out.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.SeasonPeriod;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class UtcClockAdapterTest {

    @Test
    void returnsUtcInstantFromUnderlyingClock() {
        Instant fixed = Instant.parse("2026-12-23T17:21:00Z");
        UtcClockAdapter adapter = new UtcClockAdapter(Clock.fixed(fixed, ZoneOffset.UTC));

        assertThat(adapter.nowUtc()).isEqualTo(fixed);
        assertThat(adapter.currentAnimeSeason()).isEqualTo(new SeasonPeriod(AnimeSeason.FALL, 2026));
    }

    @Test
    void resolvesSeasonBoundaryUsingJapanStandardTime() {
        // 2026-03-31T15:00:00Z == 2026-04-01T00:00:00+09:00 (JST) -> SPRING 2026
        Instant jstSpringStart = Instant.parse("2026-03-31T15:00:00Z");
        UtcClockAdapter springAdapter = new UtcClockAdapter(Clock.fixed(jstSpringStart, ZoneOffset.UTC));
        assertThat(springAdapter.currentAnimeSeason()).isEqualTo(new SeasonPeriod(AnimeSeason.SPRING, 2026));

        // 1 second earlier in JST is still 2026-03-31T23:59:59+09:00 -> WINTER 2026
        Instant jstWinterEnd = Instant.parse("2026-03-31T14:59:59Z");
        UtcClockAdapter winterAdapter = new UtcClockAdapter(Clock.fixed(jstWinterEnd, ZoneOffset.UTC));
        assertThat(winterAdapter.currentAnimeSeason()).isEqualTo(new SeasonPeriod(AnimeSeason.WINTER, 2026));
    }
}
