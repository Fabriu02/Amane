package com.amane.domain.port.out;

import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.WatchStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for personal tracker AnimeEntry records with optimistic locking (ADR-005).
 */
public interface AnimeEntryRepositoryPort {

    boolean existsByUserIdAndAnimeId(UUID userId, UUID animeId);

    Optional<AnimeEntry> findByUserIdAndAnimeId(UUID userId, UUID animeId);

    AnimeEntry save(AnimeEntry entry);

    void deleteByUserIdAndAnimeId(UUID userId, UUID animeId);

    default EntryPage findByUserId(UUID userId, WatchStatus status, int page, int size) {
        return findByUserId(userId, status, null, null, page, size);
    }

    EntryPage findByUserId(UUID userId, WatchStatus status, String genre, String query, int page, int size);

    List<AnimeEntry> findAllByUserId(UUID userId);

    record EntryPage(
            List<AnimeEntry> content,
            long totalElements,
            int totalPages
    ) {
    }
}
