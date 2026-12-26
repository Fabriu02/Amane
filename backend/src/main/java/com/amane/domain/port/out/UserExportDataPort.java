package com.amane.domain.port.out;

import com.amane.domain.model.UserDataExport.ExportedAnimeEntry;
import java.util.List;
import java.util.UUID;

/**
 * Read port supplying anime list entries enriched with external catalog IDs for GDPR export (F-AUTH-006, ADR-002).
 */
public interface UserExportDataPort {

    List<ExportedAnimeEntry> findExportEntriesByUserId(UUID userId);
}
