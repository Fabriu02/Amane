package com.amane.domain.model;

import java.util.List;

/**
 * Result of parsing an uploaded import file: parsed rows plus syntax-level parse errors (F-IMP-001).
 */
public record ParsedMalImportPayload(
        List<RawMalImportEntry> entries,
        List<MalImportRowError> parseErrors
) {
    public ParsedMalImportPayload {
        entries = entries == null ? List.of() : List.copyOf(entries);
        parseErrors = parseErrors == null ? List.of() : List.copyOf(parseErrors);
    }
}
