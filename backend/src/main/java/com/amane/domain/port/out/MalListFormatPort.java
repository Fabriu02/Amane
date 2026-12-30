package com.amane.domain.port.out;

import com.amane.domain.model.ParsedMalImportPayload;
import com.amane.domain.model.PortableAnimeListItem;
import java.util.List;

/**
 * Outbound port for parsing MAL-compatible import files and serializing MAL XML exports
 * (F-IMP-001..002, ADR-011). Keeps XML/JSON/GZIP libraries out of domain and application layers.
 */
public interface MalListFormatPort {

    ParsedMalImportPayload parseImportPayload(String filename, String contentType, byte[] rawBytes);

    byte[] serializeMalXml(String username, List<PortableAnimeListItem> items);
}
