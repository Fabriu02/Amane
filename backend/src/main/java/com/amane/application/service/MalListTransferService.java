package com.amane.application.service;

import com.amane.application.job.BayesianMetricsJob;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.ExternalAnimeData;
import com.amane.domain.model.ImportConflictPolicy;
import com.amane.domain.model.MalExportFormat;
import com.amane.domain.model.MalImportAdjustment;
import com.amane.domain.model.MalImportReport;
import com.amane.domain.model.MalImportRowError;
import com.amane.domain.model.ParsedMalImportPayload;
import com.amane.domain.model.PortableAnimeListExport;
import com.amane.domain.model.PortableAnimeListItem;
import com.amane.domain.model.RawMalImportEntry;
import com.amane.domain.model.User;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.tracker.ExportMalListUseCase;
import com.amane.domain.port.in.tracker.ImportMalListUseCase;
import com.amane.domain.port.out.AnimeCatalogPort;
import com.amane.domain.port.out.AnimeEntryRepositoryPort;
import com.amane.domain.port.out.AnimeRepositoryPort;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.MalListFormatPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service orchestrating MAL-compatible list import/export with L2-first resolution,
 * batched AniList lookup, resilient UNLINKED fallback, deterministic domain-rule adaptation,
 * collision policies and Bayesian metrics refresh (F-IMP-001..002, ADR-009, ADR-011).
 */
@Service
public class MalListTransferService implements ImportMalListUseCase, ExportMalListUseCase {

    private static final Logger log = LoggerFactory.getLogger(MalListTransferService.class);
    private static final String PROVIDER_MAL = "MAL";
    private static final String PROVIDER_ANILIST = "ANILIST";

    private final AnimeEntryRepositoryPort entryRepositoryPort;
    private final AnimeRepositoryPort animeRepositoryPort;
    private final UserRepositoryPort userRepositoryPort;
    private final AnimeCatalogPort animeCatalogPort;
    private final MalListFormatPort malListFormatPort;
    private final BayesianMetricsJob bayesianMetricsJob;
    private final IdGeneratorPort idGeneratorPort;
    private final ClockPort clockPort;

    public MalListTransferService(
            AnimeEntryRepositoryPort entryRepositoryPort,
            AnimeRepositoryPort animeRepositoryPort,
            UserRepositoryPort userRepositoryPort,
            AnimeCatalogPort animeCatalogPort,
            MalListFormatPort malListFormatPort,
            BayesianMetricsJob bayesianMetricsJob,
            IdGeneratorPort idGeneratorPort,
            ClockPort clockPort
    ) {
        this.entryRepositoryPort = entryRepositoryPort;
        this.animeRepositoryPort = animeRepositoryPort;
        this.userRepositoryPort = userRepositoryPort;
        this.animeCatalogPort = animeCatalogPort;
        this.malListFormatPort = malListFormatPort;
        this.bayesianMetricsJob = bayesianMetricsJob;
        this.idGeneratorPort = idGeneratorPort;
        this.clockPort = clockPort;
    }

    @Override
    public MalImportReport importMalList(UUID userId, ImportMalCommand command) {
        ImportConflictPolicy policy = command.onConflict() == null
                ? ImportConflictPolicy.SKIP
                : command.onConflict();
        Instant now = clockPort.nowUtc();

        ParsedMalImportPayload parsed = malListFormatPort.parseImportPayload(
                command.filename(),
                command.contentType(),
                command.content()
        );
        List<RawMalImportEntry> entries = parsed.entries();
        int totalProcessed = entries.size();
        List<MalImportAdjustment> adjustments = new ArrayList<>();
        List<MalImportRowError> errors = new ArrayList<>(parsed.parseErrors());

        Map<UUID, AnimeEntry> existingByAnimeId = new HashMap<>();
        for (AnimeEntry entry : entryRepositoryPort.findAllByUserId(userId)) {
            existingByAnimeId.put(entry.getAnimeId(), entry);
        }

        // Collect identifiers for L2-first resolution
        Set<String> distinctMalIds = new LinkedHashSet<>();
        Set<UUID> distinctAnimeIds = new LinkedHashSet<>();
        Set<String> distinctAnilistIds = new LinkedHashSet<>();
        for (RawMalImportEntry row : entries) {
            if (row.preValidationError() != null) {
                continue;
            }
            String normalizedMalId = normalizeMalId(row.malId());
            if (normalizedMalId != null) {
                distinctMalIds.add(normalizedMalId);
            }
            if (row.animeId() != null) {
                distinctAnimeIds.add(row.animeId());
            }
            if (normalizedMalId == null && row.anilistId() != null && !row.anilistId().isBlank()) {
                distinctAnilistIds.add(row.anilistId().trim());
            }
        }

        // Step 1: L2 persistent lookup (zero external cost)
        Map<String, Anime> animeByMalId = new HashMap<>();
        if (!distinctMalIds.isEmpty()) {
            Map<String, Anime> fromL2 = animeRepositoryPort.findByExternalIds(PROVIDER_MAL, distinctMalIds);
            if (fromL2 != null) {
                animeByMalId.putAll(fromL2);
            }
        }
        Map<UUID, Anime> animeById = new HashMap<>();
        for (UUID animeId : distinctAnimeIds) {
            animeRepositoryPort.findById(animeId).ifPresent(anime -> animeById.put(animeId, anime));
        }
        Map<String, Anime> animeByAnilistId = new HashMap<>();
        if (!distinctAnilistIds.isEmpty()) {
            Map<String, Anime> fromAnilist =
                    animeRepositoryPort.findByExternalIds(PROVIDER_ANILIST, distinctAnilistIds);
            if (fromAnilist != null) {
                animeByAnilistId.putAll(fromAnilist);
            }
        }

        // Step 2: batched external resolution for MAL IDs missing from L2 (50 IDs per GraphQL request)
        List<String> missingMalIds = distinctMalIds.stream()
                .filter(malId -> !animeByMalId.containsKey(malId))
                .toList();
        if (!missingMalIds.isEmpty() && !animeCatalogPort.shouldPauseBackgroundSync()) {
            try {
                List<ExternalAnimeData> fetched = animeCatalogPort.fetchByMalIds(missingMalIds);
                if (fetched != null) {
                    for (ExternalAnimeData external : fetched) {
                        if (external == null) {
                            continue;
                        }
                        Anime saved = animeRepositoryPort.upsertFromExternal(external, now);
                        if (saved != null) {
                            String extMalId = normalizeMalId(external.malId());
                            if (extMalId != null) {
                                animeByMalId.put(extMalId, saved);
                            }
                            if (external.anilistId() != null && !external.anilistId().isBlank()) {
                                animeByAnilistId.put(external.anilistId().trim(), saved);
                            }
                        }
                    }
                }
            } catch (RuntimeException ex) {
                log.warn("AniList batch resolution degraded during MAL import ({}); continuing with UNLINKED stubs.",
                        ex.getMessage());
            }
        }

        int imported = 0;
        int updated = 0;
        int skippedExisting = 0;
        int adjustedByDomainRules = 0;
        int unlinkedStubsCreated = 0;

        for (RawMalImportEntry row : entries) {
            if (row.preValidationError() != null) {
                errors.add(new MalImportRowError(
                        row.rowNumber(),
                        row.malId(),
                        row.seriesTitle(),
                        row.preValidationError()
                ));
                continue;
            }

            String normalizedMalId = normalizeMalId(row.malId());
            Anime anime = normalizedMalId == null ? null : animeByMalId.get(normalizedMalId);
            if (anime == null && row.animeId() != null) {
                anime = animeById.get(row.animeId());
            }
            if (anime == null && row.anilistId() != null && !row.anilistId().isBlank()) {
                anime = animeByAnilistId.get(row.anilistId().trim());
            }

            // Step 3: resilient UNLINKED local stub fallback
            if (anime == null) {
                if (normalizedMalId == null) {
                    errors.add(new MalImportRowError(
                            row.rowNumber(),
                            row.malId(),
                            row.seriesTitle(),
                            "Missing or invalid MAL identifier."
                    ));
                    continue;
                }
                if (row.seriesTitle() == null || row.seriesTitle().isBlank()) {
                    errors.add(new MalImportRowError(
                            row.rowNumber(),
                            row.malId(),
                            row.seriesTitle(),
                            "Missing title required to create an UNLINKED local stub."
                    ));
                    continue;
                }
                AnimeFormat format = parseFormat(row.rawSeriesType());
                Integer totalEpisodes = row.seriesEpisodes() != null && row.seriesEpisodes() > 0
                        ? row.seriesEpisodes()
                        : null;
                AiringStatus airingStatus = totalEpisodes != null
                        ? AiringStatus.FINISHED
                        : AiringStatus.AIRING;
                Anime stub = animeRepositoryPort.createUnlinkedMalStub(
                        normalizedMalId,
                        row.seriesTitle().trim(),
                        format,
                        totalEpisodes,
                        airingStatus,
                        now
                );
                animeByMalId.put(normalizedMalId, stub);
                unlinkedStubsCreated++;
                anime = stub;
            }

            WatchStatus initialStatus = mapWatchStatus(row.rawStatus());
            if (initialStatus == null) {
                errors.add(new MalImportRowError(
                        row.rowNumber(),
                        row.malId(),
                        row.seriesTitle(),
                        "Unknown or missing MAL status: " + row.rawStatus()
                ));
                continue;
            }

            Integer rawScore = row.rawScore();
            if (rawScore != null && (rawScore < 0 || rawScore > 10)) {
                errors.add(new MalImportRowError(
                        row.rowNumber(),
                        row.malId(),
                        row.seriesTitle(),
                        "Score must be between 0 and 10."
                ));
                continue;
            }
            Integer score = (rawScore == null || rawScore == 0) ? null : rawScore;

            AnimeEntry existing = existingByAnimeId.get(anime.id());
            if (existing != null && policy == ImportConflictPolicy.SKIP) {
                skippedExisting++;
                continue;
            }

            String title = anime.canonicalTitle();
            String reportedMalId = normalizedMalId != null ? normalizedMalId : row.malId();
            List<MalImportAdjustment> rowAdjustments = new ArrayList<>();
            WatchStatus mappedStatus = initialStatus;

            // RN-040: only FINISHED works with confirmed totalEpisodes can be COMPLETED
            if (mappedStatus == WatchStatus.COMPLETED
                    && (anime.airingStatus() != AiringStatus.FINISHED || anime.totalEpisodes() == null)) {
                mappedStatus = WatchStatus.WATCHING;
                rowAdjustments.add(new MalImportAdjustment(
                        reportedMalId,
                        title,
                        "RN-040",
                        "Adjusted status from COMPLETED to WATCHING because the anime is not FINISHED or lacks confirmed totalEpisodes."
                ));
            }

            // RN-002 / RN-039: normalise and clamp watched episodes
            int episodes = row.watchedEpisodes() == null ? 0 : row.watchedEpisodes();
            if (episodes < 0) {
                episodes = 0;
                rowAdjustments.add(new MalImportAdjustment(
                        reportedMalId,
                        title,
                        "RN-002",
                        "Normalized negative watched episodes to 0."
                ));
            }
            if (anime.totalEpisodes() != null && episodes > anime.totalEpisodes()) {
                episodes = anime.totalEpisodes();
                rowAdjustments.add(new MalImportAdjustment(
                        reportedMalId,
                        title,
                        "RN-002",
                        "Clamped watched episodes to totalEpisodes (" + anime.totalEpisodes() + ")."
                ));
            }

            // RN-042 / RN-003: coherent episode count for COMPLETED and auto-transition when reaching total
            if (mappedStatus == WatchStatus.COMPLETED) {
                int completedEpisodes = anime.totalEpisodes() == null ? episodes : anime.totalEpisodes();
                if (episodes != completedEpisodes) {
                    episodes = completedEpisodes;
                    rowAdjustments.add(new MalImportAdjustment(
                            reportedMalId,
                            title,
                            "RN-042",
                            "Aligned watched episodes to totalEpisodes for COMPLETED entry."
                    ));
                }
            } else if (anime.airingStatus() == AiringStatus.FINISHED
                    && anime.totalEpisodes() != null
                    && episodes == anime.totalEpisodes()) {
                mappedStatus = WatchStatus.COMPLETED;
                rowAdjustments.add(new MalImportAdjustment(
                        reportedMalId,
                        title,
                        "RN-003",
                        "Transitioned status to COMPLETED because watched episodes reached totalEpisodes."
                ));
            }

            // RN-011 / RN-035: rewatches only apply to FINISHED works with defined totalEpisodes
            int rewatches = row.rewatchCount() == null ? 0 : Math.max(0, row.rewatchCount());
            if (anime.airingStatus() != AiringStatus.FINISHED || anime.totalEpisodes() == null) {
                if (rewatches > 0) {
                    rewatches = 0;
                    rowAdjustments.add(new MalImportAdjustment(
                            reportedMalId,
                            title,
                            "RN-035",
                            "Reset rewatch count to 0 because the anime is not FINISHED or lacks confirmed totalEpisodes."
                    ));
                }
            }

            // RN-025: notes limited to 500 chars, blank notes normalised to null
            String notes = row.notes();
            if (notes != null) {
                if (notes.isBlank()) {
                    notes = null;
                } else if (notes.length() > AnimeEntry.MAX_NOTES_LENGTH) {
                    notes = notes.substring(0, AnimeEntry.MAX_NOTES_LENGTH);
                    rowAdjustments.add(new MalImportAdjustment(
                            reportedMalId,
                            title,
                            "RN-025",
                            "Truncated personal notes to 500 characters."
                    ));
                }
            }

            if (!rowAdjustments.isEmpty()) {
                adjustedByDomainRules++;
                adjustments.addAll(rowAdjustments);
            }

            AnimeEntry toSave;
            if (existing == null) {
                toSave = new AnimeEntry(
                        idGeneratorPort.nextId(),
                        userId,
                        anime.id(),
                        mappedStatus,
                        episodes,
                        rewatches,
                        false,
                        score,
                        notes,
                        0L,
                        now,
                        now
                );
                imported++;
            } else {
                toSave = new AnimeEntry(
                        existing.getId(),
                        userId,
                        anime.id(),
                        mappedStatus,
                        episodes,
                        rewatches,
                        false,
                        score,
                        notes,
                        existing.getVersion(),
                        existing.getCreatedAt(),
                        now
                );
                updated++;
            }
            AnimeEntry saved = entryRepositoryPort.save(toSave);
            existingByAnimeId.put(anime.id(), saved == null ? toSave : saved);
        }

        if (imported + updated > 0) {
            bayesianMetricsJob.recalculateRewatchMetrics();
        }

        return new MalImportReport(
                totalProcessed,
                imported,
                updated,
                skippedExisting,
                adjustedByDomainRules,
                unlinkedStubsCreated,
                adjustments,
                errors
        );
    }

    @Override
    @Transactional(readOnly = true)
    public ExportedMalList exportList(UUID userId, MalExportFormat format) {
        MalExportFormat effectiveFormat = format == null ? MalExportFormat.MAL_XML : format;
        User user = userRepositoryPort.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found: " + userId));

        List<PortableAnimeListItem> items = entryRepositoryPort.findAllByUserId(userId).stream()
                .map(this::toPortableItem)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(PortableAnimeListItem::updatedAt).reversed()
                        .thenComparing(PortableAnimeListItem::canonicalTitle, String.CASE_INSENSITIVE_ORDER))
                .toList();

        PortableAnimeListExport jsonPayload = new PortableAnimeListExport(
                clockPort.nowUtc(),
                user.getUsername(),
                items.size(),
                items
        );
        if (effectiveFormat == MalExportFormat.MAL_XML) {
            byte[] xmlBytes = malListFormatPort.serializeMalXml(user.getUsername(), items);
            return new ExportedMalList("amane-animelist.xml", "application/xml", xmlBytes, jsonPayload);
        }
        return new ExportedMalList("amane-animelist.json", "application/json", null, jsonPayload);
    }

    private PortableAnimeListItem toPortableItem(AnimeEntry entry) {
        return animeRepositoryPort.findById(entry.getAnimeId())
                .map(anime -> new PortableAnimeListItem(
                        anime.id(),
                        anime.canonicalTitle(),
                        anime.format(),
                        anime.totalEpisodes(),
                        anime.externalIds(),
                        entry.getStatus(),
                        entry.getEpisodesWatched(),
                        entry.getRewatchCount(),
                        entry.getScore(),
                        entry.getNotes(),
                        entry.getUpdatedAt()
                ))
                .orElse(null);
    }

    private String normalizeMalId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            long parsed = Long.parseLong(raw.trim());
            return parsed > 0 ? Long.toString(parsed) : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private WatchStatus mapWatchStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return null;
        }
        String normalized = rawStatus.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        return switch (normalized) {
            case "watching", "1" -> WatchStatus.WATCHING;
            case "completed", "2" -> WatchStatus.COMPLETED;
            case "on-hold", "on hold", "3" -> WatchStatus.ON_HOLD;
            case "dropped", "4" -> WatchStatus.DROPPED;
            case "plan to watch", "6", "planning" -> WatchStatus.PLANNING;
            default -> null;
        };
    }

    private AnimeFormat parseFormat(String rawFormat) {
        if (rawFormat == null || rawFormat.isBlank()) {
            return AnimeFormat.TV;
        }
        return switch (rawFormat.trim().toLowerCase(Locale.ROOT)) {
            case "movie", "film" -> AnimeFormat.MOVIE;
            case "ova" -> AnimeFormat.OVA;
            case "ona" -> AnimeFormat.ONA;
            case "special", "tv special" -> AnimeFormat.SPECIAL;
            case "tv", "tv-short", "tv short", "tv_short" -> AnimeFormat.TV;
            default -> AnimeFormat.TV;
        };
    }
}
