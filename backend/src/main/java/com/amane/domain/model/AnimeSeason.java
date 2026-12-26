package com.amane.domain.model;

import java.time.Month;
import java.util.Objects;

/**
 * Canonical quarterly anime broadcast seasons (ADR-004).
 */
public enum AnimeSeason {
    WINTER,
    SPRING,
    SUMMER,
    FALL;

    public static AnimeSeason fromMonth(Month month) {
        Objects.requireNonNull(month, "month must not be null");
        return switch (month) {
            case JANUARY, FEBRUARY, MARCH -> WINTER;
            case APRIL, MAY, JUNE -> SPRING;
            case JULY, AUGUST, SEPTEMBER -> SUMMER;
            case OCTOBER, NOVEMBER, DECEMBER -> FALL;
        };
    }
}
