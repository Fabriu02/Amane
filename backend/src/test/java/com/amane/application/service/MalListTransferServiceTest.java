package com.amane.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.amane.application.job.BayesianMetricsJob;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.CatalogStatus;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.ExternalIds;
import com.amane.domain.model.ImportConflictPolicy;
import com.amane.domain.model.MalExportFormat;
import com.amane.domain.model.MalImportAdjustment;
import com.amane.domain.model.MalImportReport;
import com.amane.domain.model.MalImportRowError;
import com.amane.domain.model.ParsedMalImportPayload;
import com.amane.domain.model.PortableAnimeListItem;
import com.amane.domain.model.RawMalImportEntry;
import com.amane.domain.model.User;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.tracker.ExportMalListUseCase.ExportedMalList;
import com.amane.domain.port.in.tracker.ImportMalListUseCase.ImportMalCommand;
import com.amane.domain.port.out.AnimeCatalogPort;
import com.amane.domain.port.out.AnimeEntryRepositoryPort;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.MalListFormatPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Tests MAL import/export application service covering T-034/T-035 and F-IMP-001..002:
 * L2-first resolution, batched AniList fallback, UNLINKED stubs, SKIP/OVERWRITE,
 * RN-002/003/004/025/035/040 adjustments, metrics refresh and export formats.
 */
class MalListTransferServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-30T03:00:00Z");

    private AnimeEntryRepositoryPort entryRepositoryPort;
    private AnimeRepositoryPort animeRepositoryPort;
    private UserRepositoryPort userRepositoryPort;
    private AnimeCatalogPort animeCatalogPort;
    private MalListFormatPort malListFormatPort;
    private BayesianMetricsJob bayesianMetricsJob;
    private IdGeneratorPort idGeneratorPort;
    private MalListTransferService service;

    @BeforeEach
    void setUp() {
        entryRepositoryPort = mock(AnimeEntryRepositoryPort.class);
        animeRepositoryPort = mock(AnimeRepositoryPort.class);
        userRepositoryPort = mock(UserRepositoryPort.class);
        animeCatalogPort = mock(AnimeCatalogPort.class);
        malListFormatPort = mock(MalListFormatPort.class);
        bayesianMetricsJob = mock(BayesianMetricsJob.class);
        idGeneratorPort = mock(IdGeneratorPort.class);
        when(idGeneratorPort.nextId()).thenAnswer(inv -> UUID.randomUUID());
        ClockPort clockPort = () -> NOW;
        service = new MalListTransferService(
                entryRepositoryPort,
                animeRepositoryPort,
                userRepositoryPort,
                animeCatalogPort,
                malListFormatPort,
                bayesianMetricsJob,
                idGeneratorPort,
                clockPort
        );
    }

    @Test
    void importsSkipScenarioAdjustsRn040CreatesUnlinkedStubAndRefreshesMetrics() {
        UUID userId = UUID.randomUUID();
        Anime airing = anime(UUID.randomUUID(), "Airing Show", AnimeFormat.TV, 12, AiringStatus.AIRING, "1");
        Anime existingAnime = anime(UUID.randomUUID(), "Existing Show", AnimeFormat.TV, 24, AiringStatus.FINISHED, "2");
        Anime stub = new Anime(
                UUID.randomUUID(), "Lost OVA", AnimeFormat.OVA, 2, 30, AiringStatus.FINISHED,
                null, null, null, null, null, CatalogStatus.UNLINKED, NOW,
                new ExternalIds(null, "3"), List.of(), List.of(), List.of(), null, null
        );
        AnimeEntry existingEntry = entry(
                userId, existingAnime, WatchStatus.WATCHING, 4, 0, 8, "mine", 2L
        );

        when(malListFormatPort.parseImportPayload(eq("animelist.xml"), eq("application/xml"), any()))
                .thenReturn(new ParsedMalImportPayload(List.of(
                        new RawMalImportEntry(1, null, "1", null, "Airing Show", "TV", 12, "Completed", 5, 0, 2, "   ", null),
                        new RawMalImportEntry(2, null, "2", null, "Existing Show", "TV", 24, "Completed", 24, 9, 0, "ignored", null),
                        new RawMalImportEntry(3, null, "3", null, "Lost OVA", "OVA", 2, "Plan to Watch", 0, null, null, null, null)
                ), List.of()));
        when(entryRepositoryPort.findAllByUserId(userId)).thenReturn(List.of(existingEntry));
        when(animeRepositoryPort.findByExternalIds(eq("MAL"), any()))
                .thenReturn(Map.of("1", airing, "2", existingAnime));
        when(animeCatalogPort.shouldPauseBackgroundSync()).thenReturn(false);
        when(animeCatalogPort.fetchByMalIds(any())).thenReturn(List.of());
        when(animeRepositoryPort.createUnlinkedMalStub(
                eq("3"), eq("Lost OVA"), eq(AnimeFormat.OVA), eq(2), eq(AiringStatus.FINISHED), eq(NOW)
        )).thenReturn(stub);
        when(idGeneratorPort.nextId()).thenReturn(UUID.randomUUID(), UUID.randomUUID());
        when(entryRepositoryPort.save(any(AnimeEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        MalImportReport report = service.importMalList(
                userId,
                new ImportMalCommand("animelist.xml", "application/xml", "<xml/>".getBytes(StandardCharsets.UTF_8), ImportConflictPolicy.SKIP)
        );

        assertThat(report.totalProcessed()).isEqualTo(3);
        assertThat(report.imported()).isEqualTo(2);
        assertThat(report.updated()).isZero();
        assertThat(report.skippedExisting()).isEqualTo(1);
        assertThat(report.adjustedByDomainRules()).isEqualTo(1);
        assertThat(report.unlinkedStubsCreated()).isEqualTo(1);
        assertThat(report.errors()).isEmpty();
        assertThat(report.adjustments()).extracting(MalImportAdjustment::ruleCode)
                .containsExactly("RN-040", "RN-035");
        assertThat(report.adjustments().getFirst().malId()).isEqualTo("1");
        assertThat(report.adjustments().getFirst().title()).isEqualTo("Airing Show");

        ArgumentCaptor<AnimeEntry> saved = ArgumentCaptor.forClass(AnimeEntry.class);
        verify(entryRepositoryPort, times(2)).save(saved.capture());
        AnimeEntry importedAiring = saved.getAllValues().get(0);
        assertThat(importedAiring.getAnimeId()).isEqualTo(airing.id());
        assertThat(importedAiring.getStatus()).isEqualTo(WatchStatus.WATCHING); // RN-040
        assertThat(importedAiring.getEpisodesWatched()).isEqualTo(5);
        assertThat(importedAiring.getRewatchCount()).isZero(); // RN-035
        assertThat(importedAiring.getScore()).isNull(); // RN-004: score 0 -> null
        assertThat(importedAiring.getNotes()).isNull(); // RN-025: blank -> null
        assertThat(importedAiring.getVersion()).isZero();
        assertThat(importedAiring.getCreatedAt()).isEqualTo(NOW);
        assertThat(importedAiring.getUpdatedAt()).isEqualTo(NOW);

        AnimeEntry importedStub = saved.getAllValues().get(1);
        assertThat(importedStub.getAnimeId()).isEqualTo(stub.id());
        assertThat(importedStub.getStatus()).isEqualTo(WatchStatus.PLANNING);
        assertThat(importedStub.getEpisodesWatched()).isZero();

        verify(animeCatalogPort).fetchByMalIds(List.of("3"));
        verify(animeRepositoryPort, never()).upsertFromExternal(any(), any());
        verify(bayesianMetricsJob).recalculateRewatchMetrics();
    }

    @Test
    void overwriteUpdatesExistingEntryResolvesBatchAndAppliesRn002Rn003Rn025Rn042Adjustments() {
        UUID userId = UUID.randomUUID();
        Anime existingAnime = anime(UUID.randomUUID(), "Existing Show", AnimeFormat.TV, 24, AiringStatus.FINISHED, "20");
        AnimeEntry existingEntry = entry(userId, existingAnime, WatchStatus.WATCHING, 1, 0, 5, "old", 3L);

        ExternalAnimeData external = new ExternalAnimeData(
                "111", "10", "Fetched Externally", AnimeFormat.TV, 12, 24, AiringStatus.FINISHED,
                null, null, null, null, null, List.of(), List.of(), List.of(), List.of()
        );
        Anime fetched = anime(UUID.randomUUID(), "Fetched Externally", AnimeFormat.TV, 12, AiringStatus.FINISHED, "10");
        Anime rn003 = anime(UUID.randomUUID(), "Reaches End", AnimeFormat.TV, 12, AiringStatus.FINISHED, "30");
        Anime rn042 = anime(UUID.randomUUID(), "Completed Mismatch", AnimeFormat.TV, 12, AiringStatus.FINISHED, "40");
        String longNotes = "n".repeat(600);

        when(malListFormatPort.parseImportPayload(any(), any(), any()))
                .thenReturn(new ParsedMalImportPayload(List.of(
                        new RawMalImportEntry(1, null, "10", null, "Fetched Externally", "TV", 12, "Completed", 12, 7, 0, "ok", null),
                        new RawMalImportEntry(2, null, "20", null, "Existing Show", "TV", 24, "Watching", -2, 8, 3, longNotes, null),
                        new RawMalImportEntry(3, null, "30", null, "Reaches End", "TV", 12, "Watching", 12, 0, 0, null, null),
                        new RawMalImportEntry(4, null, "40", null, "Completed Mismatch", "TV", 12, "Completed", 0, 9, 1, " ", null)
                ), List.of()));
        when(entryRepositoryPort.findAllByUserId(userId)).thenReturn(List.of(existingEntry));
        when(animeRepositoryPort.findByExternalIds(eq("MAL"), any()))
                .thenReturn(Map.of("20", existingAnime, "30", rn003, "40", rn042));
        when(animeCatalogPort.shouldPauseBackgroundSync()).thenReturn(false);
        when(animeCatalogPort.fetchByMalIds(List.of("10"))).thenReturn(List.of(external));
        when(animeRepositoryPort.upsertFromExternal(external, NOW)).thenReturn(fetched);
        when(idGeneratorPort.nextId()).thenReturn(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        when(entryRepositoryPort.save(any(AnimeEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        MalImportReport report = service.importMalList(
                userId,
                new ImportMalCommand("list.json", "application/json", "{}".getBytes(StandardCharsets.UTF_8), ImportConflictPolicy.OVERWRITE)
        );

        assertThat(report.totalProcessed()).isEqualTo(4);
        assertThat(report.imported()).isEqualTo(3);
        assertThat(report.updated()).isEqualTo(1);
        assertThat(report.skippedExisting()).isZero();
        assertThat(report.adjustedByDomainRules()).isEqualTo(3);
        assertThat(report.adjustments()).extracting(MalImportAdjustment::ruleCode)
                .containsExactly("RN-002", "RN-025", "RN-003", "RN-042");
        assertThat(report.errors()).isEmpty();

        ArgumentCaptor<AnimeEntry> saved = ArgumentCaptor.forClass(AnimeEntry.class);
        verify(entryRepositoryPort, times(4)).save(saved.capture());
        List<AnimeEntry> entries = saved.getAllValues();

        AnimeEntry fromExternal = entries.get(0);
        assertThat(fromExternal.getAnimeId()).isEqualTo(fetched.id());
        assertThat(fromExternal.getStatus()).isEqualTo(WatchStatus.COMPLETED);
        assertThat(fromExternal.getEpisodesWatched()).isEqualTo(12);
        assertThat(fromExternal.getScore()).isEqualTo(7);
        assertThat(fromExternal.getNotes()).isEqualTo("ok");

        AnimeEntry overwritten = entries.get(1);
        assertThat(overwritten.getId()).isEqualTo(existingEntry.getId());
        assertThat(overwritten.getVersion()).isEqualTo(3L);
        assertThat(overwritten.getCreatedAt()).isEqualTo(existingEntry.getCreatedAt());
        assertThat(overwritten.getEpisodesWatched()).isZero(); // RN-002: negative -> 0
        assertThat(overwritten.getRewatchCount()).isEqualTo(3);
        assertThat(overwritten.getScore()).isEqualTo(8);
        assertThat(overwritten.getNotes()).hasSize(AnimeEntry.MAX_NOTES_LENGTH); // RN-025 truncation
        assertThat(overwritten.getUpdatedAt()).isEqualTo(NOW);

        AnimeEntry autoCompleted = entries.get(2);
        assertThat(autoCompleted.getStatus()).isEqualTo(WatchStatus.COMPLETED); // RN-003
        assertThat(autoCompleted.getEpisodesWatched()).isEqualTo(12);
        assertThat(autoCompleted.getScore()).isNull();

        AnimeEntry alignedCompleted = entries.get(3);
        assertThat(alignedCompleted.getStatus()).isEqualTo(WatchStatus.COMPLETED);
        assertThat(alignedCompleted.getEpisodesWatched()).isEqualTo(12); // RN-042
        assertThat(alignedCompleted.getRewatchCount()).isEqualTo(1);
        assertThat(alignedCompleted.getNotes()).isNull();

        verify(animeRepositoryPort).upsertFromExternal(external, NOW);
        verify(animeRepositoryPort, never()).createUnlinkedMalStub(any(), any(), any(), any(), any(), any());
        verify(bayesianMetricsJob).recalculateRewatchMetrics();
    }

    @Test
    void reportsRowErrorsCreatesStubsAndDegradesGracefullyWhenCatalogFails() {
        UUID userId = UUID.randomUUID();
        Anime cached = anime(UUID.randomUUID(), "Cached Show", AnimeFormat.TV, 12, AiringStatus.FINISHED, "100");
        Anime stub300 = anime(UUID.randomUUID(), "Fallback Stub", AnimeFormat.MOVIE, 1, AiringStatus.FINISHED, "300");
        Anime stub400 = anime(UUID.randomUUID(), "Fallback Ok", AnimeFormat.TV, null, AiringStatus.AIRING, "400");

        when(malListFormatPort.parseImportPayload(any(), any(), any()))
                .thenReturn(new ParsedMalImportPayload(List.of(
                        new RawMalImportEntry(1, null, "9", null, "Broken Row", "TV", 12, "Watching", 0, 0, 0, null, "Syntax error"),
                        new RawMalImportEntry(2, null, "bad-id", null, "No Mal Id", "TV", 12, "Watching", 0, 0, 0, null, null),
                        new RawMalImportEntry(3, null, "100", null, "Cached Show", "TV", 12, "Weird", 0, 0, 0, null, null),
                        new RawMalImportEntry(4, null, "100", null, "Cached Show", "TV", 12, "Watching", 0, 11, 0, null, null),
                        new RawMalImportEntry(5, null, "200", null, null, "TV", 12, "Watching", 0, 0, 0, null, null),
                        new RawMalImportEntry(6, null, "300", null, "Fallback Stub", "Movie", 1, null, 0, 0, 0, null, null),
                        new RawMalImportEntry(7, null, "400", null, "Fallback Ok", null, null, "Watching", 0, null, 0, null, null)
                ), List.of()));
        when(entryRepositoryPort.findAllByUserId(userId)).thenReturn(List.of());
        when(animeRepositoryPort.findByExternalIds(eq("MAL"), any())).thenReturn(Map.of("100", cached));
        when(animeCatalogPort.shouldPauseBackgroundSync()).thenReturn(false);
        when(animeCatalogPort.fetchByMalIds(any())).thenThrow(new RuntimeException("circuit open"));
        when(animeRepositoryPort.createUnlinkedMalStub(eq("300"), any(), any(), any(), any(), any()))
                .thenReturn(stub300);
        when(animeRepositoryPort.createUnlinkedMalStub(eq("400"), any(), any(), any(), any(), any()))
                .thenReturn(stub400);
        when(idGeneratorPort.nextId()).thenReturn(UUID.randomUUID());
        when(entryRepositoryPort.save(any(AnimeEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        MalImportReport report = service.importMalList(
                userId,
                new ImportMalCommand("broken.xml", null, new byte[]{1}, ImportConflictPolicy.SKIP)
        );

        assertThat(report.totalProcessed()).isEqualTo(7);
        assertThat(report.imported()).isEqualTo(1);
        assertThat(report.updated()).isZero();
        assertThat(report.skippedExisting()).isZero();
        assertThat(report.unlinkedStubsCreated()).isEqualTo(2);
        assertThat(report.errors()).hasSize(6);
        assertThat(report.errors()).extracting(MalImportRowError::rowNumber)
                .containsExactly(1, 2, 3, 4, 5, 6);
        assertThat(report.errors().get(0).reason()).isEqualTo("Syntax error");
        assertThat(report.errors().get(1).reason()).contains("Missing or invalid MAL identifier");
        assertThat(report.errors().get(2).reason()).contains("Unknown or missing MAL status");
        assertThat(report.errors().get(3).reason()).contains("Score must be between 0 and 10");
        assertThat(report.errors().get(4).reason()).contains("Missing title required");
        assertThat(report.errors().get(5).reason()).contains("Unknown or missing MAL status: null");

        ArgumentCaptor<AnimeEntry> saved = ArgumentCaptor.forClass(AnimeEntry.class);
        verify(entryRepositoryPort).save(saved.capture());
        assertThat(saved.getValue().getAnimeId()).isEqualTo(stub400.id());
        assertThat(saved.getValue().getStatus()).isEqualTo(WatchStatus.WATCHING);
        // Stub 300 received Movie / 1 episode / FINISHED; stub 400 received default TV and AIRING
        verify(animeRepositoryPort).createUnlinkedMalStub("300", "Fallback Stub", AnimeFormat.MOVIE, 1, AiringStatus.FINISHED, NOW);
        verify(animeRepositoryPort).createUnlinkedMalStub("400", "Fallback Ok", AnimeFormat.TV, null, AiringStatus.AIRING, NOW);
        verify(bayesianMetricsJob).recalculateRewatchMetrics();
    }

    @Test
    void skipsExternalResolutionWhenRateLimitedAndDoesNotRefreshMetricsWhenNothingChanges() {
        UUID userId = UUID.randomUUID();
        Anime existingAnime = anime(UUID.randomUUID(), "Existing Show", AnimeFormat.TV, 24, AiringStatus.FINISHED, "1");
        AnimeEntry existingEntry = entry(userId, existingAnime, WatchStatus.WATCHING, 4, 0, null, null, 0L);

        when(malListFormatPort.parseImportPayload(any(), any(), any()))
                .thenReturn(new ParsedMalImportPayload(List.of(
                        new RawMalImportEntry(1, null, "1", null, "Existing Show", "TV", 24, "Completed", 24, 9, 0, null, null)
                ), List.of()));
        when(entryRepositoryPort.findAllByUserId(userId)).thenReturn(List.of(existingEntry));
        when(animeRepositoryPort.findByExternalIds(eq("MAL"), any())).thenReturn(Map.of("1", existingAnime));
        when(animeCatalogPort.shouldPauseBackgroundSync()).thenReturn(true);

        MalImportReport report = service.importMalList(
                userId,
                new ImportMalCommand("list.xml", null, new byte[]{1}, null)
        );

        assertThat(report.totalProcessed()).isEqualTo(1);
        assertThat(report.imported()).isZero();
        assertThat(report.updated()).isZero();
        assertThat(report.skippedExisting()).isEqualTo(1);
        assertThat(report.errors()).isEmpty();
        verify(animeCatalogPort, never()).fetchByMalIds(any());
        verify(entryRepositoryPort, never()).save(any());
        verifyNoInteractions(bayesianMetricsJob);
    }

    @Test
    void resolvesEntriesByInternalAnimeIdOrAnilistIdWhenMalIdIsAbsent() {
        UUID userId = UUID.randomUUID();
        Anime byId = anime(UUID.randomUUID(), "By UUID", AnimeFormat.TV, 12, AiringStatus.FINISHED, null);
        Anime byAnilist = anime(UUID.randomUUID(), "By AniList", AnimeFormat.OVA, 2, AiringStatus.FINISHED, null);

        when(malListFormatPort.parseImportPayload(any(), any(), any()))
                .thenReturn(new ParsedMalImportPayload(List.of(
                        new RawMalImportEntry(1, byId.id(), null, null, "Ignored 1", null, null, "Watching", 1, 8, 0, "n1", null),
                        new RawMalImportEntry(2, null, null, "5555", "Ignored 2", null, null, "Dropped", 0, 0, 0, "n2", null)
                ), List.of()));
        when(entryRepositoryPort.findAllByUserId(userId)).thenReturn(List.of());
        when(animeRepositoryPort.findById(byId.id())).thenReturn(Optional.of(byId));
        when(animeRepositoryPort.findByExternalIds(eq("ANILIST"), any())).thenReturn(Map.of("5555", byAnilist));
        when(entryRepositoryPort.save(any(AnimeEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        MalImportReport report = service.importMalList(
                userId,
                new ImportMalCommand("portable.json", "application/json", new byte[]{1}, ImportConflictPolicy.SKIP)
        );

        assertThat(report.imported()).isEqualTo(2);
        assertThat(report.errors()).isEmpty();
        ArgumentCaptor<AnimeEntry> saved = ArgumentCaptor.forClass(AnimeEntry.class);
        verify(entryRepositoryPort, times(2)).save(saved.capture());
        assertThat(saved.getAllValues().get(0).getAnimeId()).isEqualTo(byId.id());
        assertThat(saved.getAllValues().get(0).getStatus()).isEqualTo(WatchStatus.WATCHING);
        assertThat(saved.getAllValues().get(1).getAnimeId()).isEqualTo(byAnilist.id());
        assertThat(saved.getAllValues().get(1).getStatus()).isEqualTo(WatchStatus.DROPPED);
        verify(animeRepositoryPort, never()).findByExternalIds(eq("MAL"), any());
        verify(animeCatalogPort, never()).fetchByMalIds(any());
    }

    @Test
    void mapsAllMalStatusAliasesWhenResolvingEntriesFromLocalCache() {
        UUID userId = UUID.randomUUID();
        String[] statuses = {
                "Watching", "1", "Completed", "2", "On_Hold", "3",
                "Dropped", "4", "Plan to Watch", "6", "on hold", "planning"
        };
        WatchStatus[] expected = {
                WatchStatus.WATCHING, WatchStatus.WATCHING, WatchStatus.COMPLETED, WatchStatus.COMPLETED,
                WatchStatus.ON_HOLD, WatchStatus.ON_HOLD, WatchStatus.DROPPED, WatchStatus.DROPPED,
                WatchStatus.PLANNING, WatchStatus.PLANNING, WatchStatus.ON_HOLD, WatchStatus.PLANNING
        };
        Map<String, Anime> cache = new LinkedHashMap<>();
        List<RawMalImportEntry> rows = new ArrayList<>();
        for (int i = 0; i < statuses.length; i++) {
            String malId = String.valueOf(101 + i);
            cache.put(malId, anime(UUID.randomUUID(), "Show " + malId, AnimeFormat.TV, 12, AiringStatus.FINISHED, malId));
            int watched = expected[i] == WatchStatus.COMPLETED ? 12 : 0;
            rows.add(new RawMalImportEntry(
                    i + 1, null, malId, null, "Show " + malId, "TV", 12, statuses[i], watched, 0, 0, "", null
            ));
        }

        when(malListFormatPort.parseImportPayload(any(), any(), any()))
                .thenReturn(new ParsedMalImportPayload(rows, List.of()));
        when(entryRepositoryPort.findAllByUserId(userId)).thenReturn(List.of());
        when(animeRepositoryPort.findByExternalIds(eq("MAL"), any())).thenReturn(cache);

        MalImportReport report = service.importMalList(
                userId,
                new ImportMalCommand("aliases.xml", null, new byte[]{1}, ImportConflictPolicy.SKIP)
        );

        assertThat(report.imported()).isEqualTo(12);
        assertThat(report.errors()).isEmpty();
        ArgumentCaptor<AnimeEntry> saved = ArgumentCaptor.forClass(AnimeEntry.class);
        verify(entryRepositoryPort, times(12)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(AnimeEntry::getStatus).containsExactly(expected);
        verify(bayesianMetricsJob).recalculateRewatchMetrics();
    }

    @Test
    void createsStubsAcrossAllMalFormatsAndDefaultsUnknownFormatsToTv() {
        UUID userId = UUID.randomUUID();
        String[] rawTypes = {"Movie", "OVA", "ONA", "Special", "TV Short", null};
        AnimeFormat[] expectedFormats = {
                AnimeFormat.MOVIE, AnimeFormat.OVA, AnimeFormat.ONA, AnimeFormat.SPECIAL, AnimeFormat.TV, AnimeFormat.TV
        };
        List<RawMalImportEntry> rows = new ArrayList<>();
        for (int i = 0; i < rawTypes.length; i++) {
            rows.add(new RawMalImportEntry(
                    i + 1, null, String.valueOf(201 + i), null, "Stub " + i, rawTypes[i], null,
                    "Plan to Watch", 0, null, 0, null, null
            ));
        }

        when(malListFormatPort.parseImportPayload(any(), any(), any()))
                .thenReturn(new ParsedMalImportPayload(rows, List.of()));
        when(entryRepositoryPort.findAllByUserId(userId)).thenReturn(List.of());
        when(animeRepositoryPort.findByExternalIds(eq("MAL"), any())).thenReturn(Map.of());
        when(animeCatalogPort.shouldPauseBackgroundSync()).thenReturn(false);
        when(animeCatalogPort.fetchByMalIds(any())).thenReturn(List.of());
        when(animeRepositoryPort.createUnlinkedMalStub(anyString(), any(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    String title = inv.getArgument(1);
                    AnimeFormat format = inv.getArgument(2);
                    Integer episodes = inv.getArgument(3);
                    AiringStatus airingStatus = inv.getArgument(4);
                    return anime(UUID.randomUUID(), title, format, episodes, airingStatus, null);
                });

        MalImportReport report = service.importMalList(
                userId,
                new ImportMalCommand("stubs.xml", null, new byte[]{1}, ImportConflictPolicy.SKIP)
        );

        assertThat(report.imported()).isEqualTo(6);
        assertThat(report.unlinkedStubsCreated()).isEqualTo(6);
        assertThat(report.errors()).isEmpty();
        ArgumentCaptor<AnimeFormat> formats = ArgumentCaptor.forClass(AnimeFormat.class);
        verify(animeRepositoryPort, times(6))
                .createUnlinkedMalStub(anyString(), anyString(), formats.capture(), any(), any(), any());
        assertThat(formats.getAllValues()).containsExactly(expectedFormats);
        verify(bayesianMetricsJob).recalculateRewatchMetrics();
    }

    @Test
    @SuppressWarnings("unchecked")
    void exportsXmlAndJsonWithStableOrderingAndRejectsUnknownUsers() {
        UUID userId = UUID.randomUUID();
        User user = User.createPendingOnboarding(userId, "sakura@example.com", NOW.minusSeconds(1000));
        user.completeOnboarding("Sakura01");
        when(userRepositoryPort.findById(userId)).thenReturn(Optional.of(user));

        Anime older = anime(UUID.randomUUID(), "Older", AnimeFormat.TV, 24, AiringStatus.FINISHED, "10");
        Anime newer = anime(UUID.randomUUID(), "Newer", AnimeFormat.MOVIE, 1, AiringStatus.FINISHED, "20");
        UUID missingAnimeId = UUID.randomUUID();

        AnimeEntry olderEntry = new AnimeEntry(
                UUID.randomUUID(), userId, older.id(), WatchStatus.COMPLETED, 24, 2, false, 9, "Great",
                0L, NOW.minusSeconds(500), NOW.minusSeconds(400)
        );
        AnimeEntry newerEntry = new AnimeEntry(
                UUID.randomUUID(), userId, newer.id(), WatchStatus.WATCHING, 0, 0, false, null, null,
                0L, NOW.minusSeconds(300), NOW.minusSeconds(100)
        );
        AnimeEntry orphanEntry = new AnimeEntry(
                UUID.randomUUID(), userId, missingAnimeId, WatchStatus.PLANNING, 0, 0, false, null, null,
                0L, NOW.minusSeconds(200), NOW.minusSeconds(50)
        );

        when(entryRepositoryPort.findAllByUserId(userId)).thenReturn(List.of(olderEntry, orphanEntry, newerEntry));
        when(animeRepositoryPort.findById(older.id())).thenReturn(Optional.of(older));
        when(animeRepositoryPort.findById(newer.id())).thenReturn(Optional.of(newer));
        when(animeRepositoryPort.findById(missingAnimeId)).thenReturn(Optional.empty());
        byte[] xmlBytes = "<myanimelist/>".getBytes(StandardCharsets.UTF_8);
        when(malListFormatPort.serializeMalXml(eq("Sakura01"), any())).thenReturn(xmlBytes);

        ExportedMalList xml = service.exportList(userId, MalExportFormat.MAL_XML);

        assertThat(xml.filename()).isEqualTo("amane-animelist.xml");
        assertThat(xml.contentType()).isEqualTo("application/xml");
        assertThat(xml.bytes()).isEqualTo(xmlBytes);
        assertThat(xml.jsonPayload().username()).isEqualTo("Sakura01");
        assertThat(xml.jsonPayload().totalEntries()).isEqualTo(2);
        assertThat(xml.jsonPayload().exportedAt()).isEqualTo(NOW);
        assertThat(xml.jsonPayload().items()).extracting(PortableAnimeListItem::canonicalTitle)
                .containsExactly("Newer", "Older");

        ArgumentCaptor<List<PortableAnimeListItem>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(malListFormatPort).serializeMalXml(eq("Sakura01"), itemsCaptor.capture());
        assertThat(itemsCaptor.getValue()).hasSize(2);
        assertThat(itemsCaptor.getValue().getFirst().externalIds().malId()).isEqualTo("20");

        ExportedMalList json = service.exportList(userId, MalExportFormat.MAL_JSON);
        assertThat(json.filename()).isEqualTo("amane-animelist.json");
        assertThat(json.contentType()).isEqualTo("application/json");
        assertThat(json.bytes()).isNull();
        assertThat(json.jsonPayload().totalEntries()).isEqualTo(2);

        ExportedMalList defaulted = service.exportList(userId, null);
        assertThat(defaulted.filename()).isEqualTo("amane-animelist.xml");

        UUID unknownUser = UUID.randomUUID();
        when(userRepositoryPort.findById(unknownUser)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.exportList(unknownUser, MalExportFormat.MAL_XML))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "USER_NOT_FOUND");
    }

    private static Anime anime(
            UUID id,
            String title,
            AnimeFormat format,
            Integer totalEpisodes,
            AiringStatus airingStatus,
            String malId
    ) {
        return new Anime(
                id, title, format, totalEpisodes, 24, airingStatus,
                null, null, null, null, null, CatalogStatus.LINKED, NOW,
                new ExternalIds(null, malId), List.of(), List.of(), List.of(), null, null
        );
    }

    private static AnimeEntry entry(
            UUID userId,
            Anime anime,
            WatchStatus status,
            int episodesWatched,
            int rewatchCount,
            Integer score,
            String notes,
            long version
    ) {
        return new AnimeEntry(
                UUID.randomUUID(), userId, anime.id(), status, episodesWatched, rewatchCount,
                false, score, notes, version, NOW.minusSeconds(3600), NOW.minusSeconds(60)
        );
    }
}
