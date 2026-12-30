package com.amane.domain.model;

import java.util.UUID;

/**
 * Raw row parsed from a MAL XML/XML.GZ or portable JSON import payload before domain resolution
 * (F-IMP-001, ADR-011).
 */
public record RawMalImportEntry(
        int rowNumber,
        UUID animeId,
        String malId,
        String anilistId,
        String seriesTitle,
        String rawSeriesType,
        Integer seriesEpisodes,
        String rawStatus,
        Integer watchedEpisodes,
        Integer rawScore,
        Integer rewatchCount,
        String notes,
        String preValidationError
) {
}
