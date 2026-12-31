package com.amane.domain.port.out;

import com.amane.domain.model.UserDataExport.ExportedAnimeEntry;
import com.amane.domain.model.UserDataExport.ExportedEpisodeRating;
import com.amane.domain.model.UserDataExport.ExportedFavoriteAnimeItem;
import java.util.List;
import java.util.UUID;

/**
 * Read port supplying anime list entries, ordered favorites and episode ratings for GDPR export
 * (F-AUTH-006, F-PRF-002, ADR-002, ADR-012, ADR-013).
 */
public interface UserExportDataPort {

    List<ExportedAnimeEntry> findExportEntriesByUserId(UUID userId);

    List<ExportedFavoriteAnimeItem> findExportFavoritesByUserId(UUID userId);

    List<ExportedEpisodeRating> findExportEpisodeRatingsByUserId(UUID userId);
}
