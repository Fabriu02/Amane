package com.amane.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * External episode metadata resolved through {@code AnimeEpisodeCatalogPort} (ADR-012 §2.1).
 */
public record ExternalEpisodeData(
        int episodeNumber,
        String title,
        String romanjiTitle,
        LocalDate airedDate,
        boolean filler,
        boolean recap,
        BigDecimal externalScore
) {
}
