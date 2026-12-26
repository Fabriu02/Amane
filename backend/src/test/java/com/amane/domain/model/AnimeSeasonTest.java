package com.amane.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Month;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AnimeSeasonTest {

    @ParameterizedTest
    @CsvSource({
        "JANUARY, WINTER",
        "FEBRUARY, WINTER",
        "MARCH, WINTER",
        "APRIL, SPRING",
        "MAY, SPRING",
        "JUNE, SPRING",
        "JULY, SUMMER",
        "AUGUST, SUMMER",
        "SEPTEMBER, SUMMER",
        "OCTOBER, FALL",
        "NOVEMBER, FALL",
        "DECEMBER, FALL"
    })
    void mapsEveryMonthToCanonicalAnimeSeason(Month month, AnimeSeason expected) {
        assertThat(AnimeSeason.fromMonth(month)).isEqualTo(expected);
    }

    @Test
    void rejectsNullMonth() {
        assertThatThrownBy(() -> AnimeSeason.fromMonth(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void validatesSeasonPeriodBounds() {
        SeasonPeriod valid = new SeasonPeriod(AnimeSeason.FALL, 2026);
        assertThat(valid.season()).isEqualTo(AnimeSeason.FALL);
        assertThat(valid.year()).isEqualTo(2026);

        assertThatThrownBy(() -> new SeasonPeriod(null, 2026))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SeasonPeriod(AnimeSeason.WINTER, 1800))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
