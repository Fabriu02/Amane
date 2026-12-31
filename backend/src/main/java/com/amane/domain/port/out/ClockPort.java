package com.amane.domain.port.out;

import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.SeasonPeriod;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

/**
 * Outbound port for deterministic UTC time and JST anime season resolution (ADR-004).
 */
public interface ClockPort {

    ZoneId JAPAN_STANDARD_TIME = ZoneId.of("Asia/Tokyo");

    Instant nowUtc();

    default LocalDate todayUtc() {
        return LocalDate.ofInstant(nowUtc(), ZoneOffset.UTC);
    }

    default SeasonPeriod currentAnimeSeason() {
        ZonedDateTime jstNow = nowUtc().atZone(JAPAN_STANDARD_TIME);
        return new SeasonPeriod(AnimeSeason.fromMonth(jstNow.getMonth()), jstNow.getYear());
    }
}
