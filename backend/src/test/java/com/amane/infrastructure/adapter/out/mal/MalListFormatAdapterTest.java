package com.amane.infrastructure.adapter.out.mal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.ParsedMalImportPayload;
import com.amane.domain.model.PortableAnimeListItem;
import com.amane.domain.model.RawMalImportEntry;
import com.amane.domain.model.WatchStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;

/**
 * Deterministic parser/serializer tests for MAL XML/XML.GZ/JSON import and MAL XML export
 * (T-034, T-035, F-IMP-001..002, ADR-011).
 */
class MalListFormatAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-30T03:00:00Z");

    private final MalListFormatAdapter adapter = new MalListFormatAdapter(new ObjectMapper());

    @Test
    void parsesMalXmlWithAllFieldsAndNullsForMissingOrInvalidOptionalValues() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <myanimelist>
                  <myinfo>
                    <user_name>sakura</user_name>
                    <user_total_anime>2</user_total_anime>
                  </myinfo>
                  <anime>
                    <series_animedb_id>9253</series_animedb_id>
                    <series_title>Steins;Gate</series_title>
                    <series_type>TV</series_type>
                    <series_episodes>24</series_episodes>
                    <my_watched_episodes>12</my_watched_episodes>
                    <my_score>9</my_score>
                    <my_status>Watching</my_status>
                    <my_times_watched>2</my_times_watched>
                    <my_comments>Great show</my_comments>
                  </anime>
                  <anime>
                    <series_animedb_id>500</series_animedb_id>
                    <series_title>Minimal Entry</series_title>
                    <series_type>Movie</series_type>
                    <series_episodes>not-a-number</series_episodes>
                    <my_watched_episodes></my_watched_episodes>
                    <my_score>abc</my_score>
                    <my_status>Plan to Watch</my_status>
                  </anime>
                </myanimelist>
                """;

        ParsedMalImportPayload parsed = adapter.parseImportPayload("animelist.xml", "application/xml", xml.getBytes(StandardCharsets.UTF_8));

        assertThat(parsed.parseErrors()).isEmpty();
        assertThat(parsed.entries()).hasSize(2);

        RawMalImportEntry first = parsed.entries().get(0);
        assertThat(first.rowNumber()).isEqualTo(1);
        assertThat(first.malId()).isEqualTo("9253");
        assertThat(first.seriesTitle()).isEqualTo("Steins;Gate");
        assertThat(first.rawSeriesType()).isEqualTo("TV");
        assertThat(first.seriesEpisodes()).isEqualTo(24);
        assertThat(first.watchedEpisodes()).isEqualTo(12);
        assertThat(first.rawScore()).isEqualTo(9);
        assertThat(first.rawStatus()).isEqualTo("Watching");
        assertThat(first.rewatchCount()).isEqualTo(2);
        assertThat(first.notes()).isEqualTo("Great show");

        RawMalImportEntry second = parsed.entries().get(1);
        assertThat(second.rowNumber()).isEqualTo(2);
        assertThat(second.seriesEpisodes()).isNull();
        assertThat(second.watchedEpisodes()).isNull();
        assertThat(second.rawScore()).isNull();
        assertThat(second.rewatchCount()).isNull();
        assertThat(second.notes()).isNull();
        assertThat(first.preValidationError()).isNull();
    }

    @Test
    void parsesGzippedXmlByExtensionOrMagicBytes() throws IOException {
        String xml = """
                <myanimelist>
                  <anime>
                    <series_animedb_id>1</series_animedb_id>
                    <series_title>Cowboy Bebop</series_title>
                    <series_type>TV</series_type>
                    <my_status>Completed</my_status>
                    <my_watched_episodes>26</my_watched_episodes>
                    <my_score>10</my_score>
                  </anime>
                </myanimelist>
                """;
        byte[] gzip = gzip(xml.getBytes(StandardCharsets.UTF_8));

        ParsedMalImportPayload byExtension = adapter.parseImportPayload("list.xml.gz", "application/gzip", gzip);
        ParsedMalImportPayload byMagic = adapter.parseImportPayload("list.bin", null, gzip);

        assertThat(byExtension.entries()).hasSize(1);
        assertThat(byExtension.entries().getFirst().seriesTitle()).isEqualTo("Cowboy Bebop");
        assertThat(byMagic.entries()).hasSize(1);
        assertThat(byMagic.entries().getFirst().malId()).isEqualTo("1");
    }

    @Test
    void parsesPortableJsonExportAndDirectArrayIncludingRowLevelErrors() {
        UUID animeId = UUID.randomUUID();
        String exportJson = """
                {
                  "exportedAt": "2026-12-30T03:00:00Z",
                  "username": "sakura",
                  "totalEntries": 1,
                  "items": [
                    {
                      "animeId": "%s",
                      "canonicalTitle": "Frieren",
                      "format": "TV",
                      "totalEpisodes": 28,
                      "externalIds": { "anilistId": "154587", "malId": "52991" },
                      "status": "COMPLETED",
                      "episodesWatched": 28,
                      "rewatchCount": 1,
                      "score": 10,
                      "notes": "Masterpiece",
                      "updatedAt": "2026-12-30T03:00:00Z"
                    }
                  ]
                }
                """.formatted(animeId);

        ParsedMalImportPayload parsedExport = adapter.parseImportPayload("amane.json", "application/json", exportJson.getBytes(StandardCharsets.UTF_8));
        assertThat(parsedExport.entries()).hasSize(1);
        RawMalImportEntry entry = parsedExport.entries().getFirst();
        assertThat(entry.animeId()).isEqualTo(animeId);
        assertThat(entry.malId()).isEqualTo("52991");
        assertThat(entry.anilistId()).isEqualTo("154587");
        assertThat(entry.seriesTitle()).isEqualTo("Frieren");
        assertThat(entry.rawSeriesType()).isEqualTo("TV");
        assertThat(entry.seriesEpisodes()).isEqualTo(28);
        assertThat(entry.rawStatus()).isEqualTo("COMPLETED");
        assertThat(entry.watchedEpisodes()).isEqualTo(28);
        assertThat(entry.rewatchCount()).isEqualTo(1);
        assertThat(entry.rawScore()).isEqualTo(10);
        assertThat(entry.notes()).isEqualTo("Masterpiece");

        String directArray = """
                [
                  { "animeId": "not-a-uuid", "title": "Alt title", "malId": "77", "status": "WATCHING", "episodesWatched": 3 },
                  "not-an-object"
                ]
                """;
        ParsedMalImportPayload parsedArray = adapter.parseImportPayload("items.json", null, directArray.getBytes(StandardCharsets.UTF_8));
        assertThat(parsedArray.entries()).hasSize(1);
        assertThat(parsedArray.entries().getFirst().animeId()).isNull();
        assertThat(parsedArray.entries().getFirst().seriesTitle()).isEqualTo("Alt title");
        assertThat(parsedArray.entries().getFirst().malId()).isEqualTo("77");
        assertThat(parsedArray.parseErrors()).hasSize(1);
        assertThat(parsedArray.parseErrors().getFirst().rowNumber()).isEqualTo(2);
        assertThat(parsedArray.parseErrors().getFirst().reason()).contains("JSON object");

        String listWrapper = """
                { "list": [ { "animeId": null, "canonicalTitle": "Wrapped" } ] }
                """;
        ParsedMalImportPayload parsedList = adapter.parseImportPayload("wrapped.json", null, listWrapper.getBytes(StandardCharsets.UTF_8));
        assertThat(parsedList.entries()).hasSize(1);
        assertThat(parsedList.entries().getFirst().seriesTitle()).isEqualTo("Wrapped");
    }

    @Test
    void rejectsXxeMalformedXmlAndWrongRootElement() {
        String xxe = """
                <?xml version="1.0"?>
                <!DOCTYPE myanimelist [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
                <myanimelist><anime><series_title>&xxe;</series_title></anime></myanimelist>
                """;
        assertError(() -> adapter.parseImportPayload("xxe.xml", "application/xml", xxe.getBytes(StandardCharsets.UTF_8)),
                "INVALID_IMPORT_FORMAT");
        assertError(() -> adapter.parseImportPayload("broken.xml", null, "<myanimelist><anime>".getBytes(StandardCharsets.UTF_8)),
                "INVALID_IMPORT_FORMAT");
        assertError(() -> adapter.parseImportPayload("wrong.xml", null, "<other><anime/></other>".getBytes(StandardCharsets.UTF_8)),
                "INVALID_IMPORT_FORMAT");
        assertError(() -> adapter.parseImportPayload("garbage.gz", null, "not gzip".getBytes(StandardCharsets.UTF_8)),
                "INVALID_IMPORT_FORMAT");
    }

    @Test
    void rejectsEmptyOversizedInvalidJsonAndUnknownContent() {
        assertError(() -> adapter.parseImportPayload("empty.xml", null, new byte[0]), "EMPTY_IMPORT_FILE");
        assertError(() -> adapter.parseImportPayload("null.xml", null, null), "EMPTY_IMPORT_FILE");

        byte[] tooLarge = new byte[5 * 1024 * 1024 + 1];
        Arrays.fill(tooLarge, (byte) ' ');
        tooLarge[0] = '<';
        assertError(() -> adapter.parseImportPayload("big.xml", null, tooLarge), "IMPORT_FILE_TOO_LARGE");

        assertError(() -> adapter.parseImportPayload("bad.json", null, "{invalid".getBytes(StandardCharsets.UTF_8)),
                "INVALID_IMPORT_FORMAT");
        assertError(() -> adapter.parseImportPayload("shape.json", null, "{\"unexpected\":true}".getBytes(StandardCharsets.UTF_8)),
                "INVALID_IMPORT_FORMAT");
        assertError(() -> adapter.parseImportPayload("null.json", null, "null".getBytes(StandardCharsets.UTF_8)),
                "INVALID_IMPORT_FORMAT");
        assertError(() -> adapter.parseImportPayload("text.txt", null, "plain text".getBytes(StandardCharsets.UTF_8)),
                "INVALID_IMPORT_FORMAT");
    }

    @Test
    void rejectsGzipBombExceeding15MbDecompressed() throws IOException {
        byte[] gzip;
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream();
             GZIPOutputStream gos = new GZIPOutputStream(bos)) {
            byte[] chunk = new byte[64 * 1024];
            Arrays.fill(chunk, (byte) ' ');
            for (int i = 0; i < 256; i++) { // 16 MB of decompressed whitespace
                gos.write(chunk);
            }
            gos.finish();
            gzip = bos.toByteArray();
        }

        assertError(() -> adapter.parseImportPayload("bomb.xml.gz", null, gzip),
                "IMPORT_DECOMPRESSED_LIMIT_EXCEEDED");
    }

    @Test
    void rejectsMoreThan2500EntriesInXmlAndJson() {
        StringBuilder xml = new StringBuilder("<myanimelist>");
        for (int i = 0; i < 2501; i++) {
            xml.append("<anime><series_animedb_id>").append(i + 1).append("</series_animedb_id></anime>");
        }
        xml.append("</myanimelist>");
        assertError(() -> adapter.parseImportPayload("too-many.xml", null, xml.toString().getBytes(StandardCharsets.UTF_8)),
                "IMPORT_LIMIT_EXCEEDED");

        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < 2501; i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append("{}");
        }
        json.append(']');
        assertError(() -> adapter.parseImportPayload("too-many.json", null, json.toString().getBytes(StandardCharsets.UTF_8)),
                "IMPORT_LIMIT_EXCEEDED");
    }

    @Test
    void serializesMalXmlWithCountsCdataEscapingAndRoundTripsThroughImporter() {
        PortableAnimeListItem tricky = new PortableAnimeListItem(
                UUID.randomUUID(),
                "A <&> B",
                AnimeFormat.MOVIE,
                1,
                new ExternalIds("154587", "52991"),
                WatchStatus.COMPLETED,
                1,
                2,
                9,
                "note ]]> end",
                NOW
        );
        PortableAnimeListItem minimal = new PortableAnimeListItem(
                UUID.randomUUID(),
                "Minimal & Title",
                AnimeFormat.ONA,
                null,
                null,
                WatchStatus.WATCHING,
                3,
                0,
                null,
                null,
                NOW
        );

        byte[] xmlBytes = adapter.serializeMalXml("sakura & co", List.of(tricky, minimal));
        String xml = new String(xmlBytes, StandardCharsets.UTF_8);

        assertThat(xml).startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
        assertThat(xml).contains("<myanimelist>");
        assertThat(xml).contains("<user_name>sakura &amp; co</user_name>");
        assertThat(xml).contains("<user_total_anime>2</user_total_anime>");
        assertThat(xml).contains("<user_total_watching>1</user_total_watching>");
        assertThat(xml).contains("<user_total_completed>1</user_total_completed>");
        assertThat(xml).contains("<user_total_onhold>0</user_total_onhold>");
        assertThat(xml).contains("<user_total_dropped>0</user_total_dropped>");
        assertThat(xml).contains("<user_total_plantowatch>0</user_total_plantowatch>");
        assertThat(xml).contains("<![CDATA[note ]]]]><![CDATA[> end]]>");
        assertThat(xml).contains("<series_animedb_id>0</series_animedb_id>");
        assertThat(xml).contains("<series_episodes>0</series_episodes>");
        assertThat(xml).contains("<my_score>0</my_score>");

        // Re-import our own mal-xml export: valid <myanimelist> and lossless fields (F-IMP-002)
        ParsedMalImportPayload roundTrip = adapter.parseImportPayload("amane-animelist.xml", "application/xml", xmlBytes);
        assertThat(roundTrip.parseErrors()).isEmpty();
        assertThat(roundTrip.entries()).hasSize(2);

        RawMalImportEntry first = roundTrip.entries().get(0);
        assertThat(first.malId()).isEqualTo("52991");
        assertThat(first.seriesTitle()).isEqualTo("A <&> B");
        assertThat(first.rawSeriesType()).isEqualTo("Movie");
        assertThat(first.seriesEpisodes()).isEqualTo(1);
        assertThat(first.watchedEpisodes()).isEqualTo(1);
        assertThat(first.rawScore()).isEqualTo(9);
        assertThat(first.rawStatus()).isEqualTo("Completed");
        assertThat(first.rewatchCount()).isEqualTo(2);
        assertThat(first.notes()).isEqualTo("note ]]> end");

        RawMalImportEntry second = roundTrip.entries().get(1);
        assertThat(second.seriesTitle()).isEqualTo("Minimal & Title");
        assertThat(second.rawSeriesType()).isEqualTo("ONA");
        assertThat(second.rawStatus()).isEqualTo("Watching");
        assertThat(second.watchedEpisodes()).isEqualTo(3);

        // Blank / empty export produces a valid empty MAL XML document
        String emptyXml = new String(adapter.serializeMalXml(null, null), StandardCharsets.UTF_8);
        assertThat(emptyXml).contains("<user_name></user_name>");
        assertThat(emptyXml).contains("<user_total_anime>0</user_total_anime>");
    }

    private static byte[] gzip(byte[] input) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (GZIPOutputStream gos = new GZIPOutputStream(bos)) {
            gos.write(input);
        }
        return bos.toByteArray();
    }

    private static void assertError(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(DomainRuleViolationException.class)
                .extracting("errorCode")
                .isEqualTo(errorCode);
    }
}
