package com.amane.domain.port.in.tracker;

import com.amane.domain.model.ImportConflictPolicy;
import com.amane.domain.model.MalImportReport;
import java.util.UUID;

/**
 * Inbound port for importing a MyAnimeList-compatible anime list (F-IMP-001, ADR-011).
 */
public interface ImportMalListUseCase {

    MalImportReport importMalList(UUID userId, ImportMalCommand command);

    record ImportMalCommand(
            String filename,
            String contentType,
            byte[] content,
            ImportConflictPolicy onConflict
    ) {
    }
}
