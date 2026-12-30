package com.amane.domain.port.in.tracker;

import com.amane.domain.model.MalExportFormat;
import com.amane.domain.model.PortableAnimeListExport;
import java.util.UUID;

/**
 * Inbound port for exporting a personal anime list in MyAnimeList XML or portable JSON format
 * (F-IMP-002, ADR-011).
 */
public interface ExportMalListUseCase {

    ExportedMalList exportList(UUID userId, MalExportFormat format);

    record ExportedMalList(
            String filename,
            String contentType,
            byte[] bytes,
            PortableAnimeListExport jsonPayload
    ) {
    }
}
