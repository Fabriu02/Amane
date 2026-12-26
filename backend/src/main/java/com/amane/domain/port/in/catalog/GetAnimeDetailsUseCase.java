package com.amane.domain.port.in.catalog;

import com.amane.domain.model.Anime;
import java.util.UUID;

/**
 * Retrieves detailed anime metadata with L2 read-through refresh and stale-if-error fallback (F-TRK-001, ADR-003).
 */
public interface GetAnimeDetailsUseCase {

    Anime getById(UUID animeId);
}
