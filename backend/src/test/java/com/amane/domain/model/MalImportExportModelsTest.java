package com.amane.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Pure domain tests for MAL import/export value objects (F-IMP-001..002, ADR-011).
 */
class MalImportExportModelsTest {

    private static final Instant NOW = Instant.parse("2026-12-30T03:00:00Z");

    @Test
    void malExportFormatParsesQueryParamCaseInsensitivelyWithXmlDefault() {
        assertThat(MalExportFormat.fromQueryParam(null)).isEqualTo(MalExportFormat.MAL_XML);
        assertThat(MalExportFormat.fromQueryParam("  ")).isEqualTo(MalExportFormat.MAL_XML);
        assertThat(MalExportFormat.fromQueryParam("mal-xml")).isEqualTo(MalExportFormat.MAL_XML);
        assertThat(MalExportFormat.fromQueryParam(" MAL-JSON ")).isEqualTo(MalExportFormat.MAL_JSON);
        assertThatThrownBy(() -> MalExportFormat.fromQueryParam("csv"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported export format");
    }

    @Test
    void importReportAndParsedPayloadNormaliseNullCollections() {
        MalImportReport report = new MalImportReport(1, 1, 0, 0, 0, 0, null, null);
        assertThat(report.adjustments()).isEmpty();
        assertThat(report.errors()).isEmpty();

        ParsedMalImportPayload payload = new ParsedMalImportPayload(null, null);
        assertThat(payload.entries()).isEmpty();
        assertThat(payload.parseErrors()).isEmpty();
    }

    @Test
    void portableExportNormalisesNullItemsAndDefaultsMissingExternalIds() {
        PortableAnimeListExport export = new PortableAnimeListExport(NOW, "Sakura01", 0, null);
        assertThat(export.items()).isEmpty();

        PortableAnimeListItem item = new PortableAnimeListItem(
                UUID.randomUUID(), "Title", AnimeFormat.TV, null, null, WatchStatus.PLANNING,
                0, 0, null, null, NOW
        );
        assertThat(item.externalIds().anilistId()).isNull();
        assertThat(item.externalIds().malId()).isNull();

        assertThatThrownBy(() -> new PortableAnimeListExport(NOW, null, 0, List.of()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PortableAnimeListItem(
                null, "Title", AnimeFormat.TV, null, null, WatchStatus.PLANNING, 0, 0, null, null, NOW
        )).isInstanceOf(NullPointerException.class);
    }
}
