package com.amane.domain.port.in.tracker;

import com.amane.domain.model.Anime;
import com.amane.domain.model.AnimeEntry;
import com.amane.domain.model.WatchStatus;
import java.util.UUID;

/**
 * Adds a new anime entry to the authenticated user's personal tracker (F-TRK-002, RN-001, RN-040, RN-042).
 */
public interface AddAnimeToListUseCase {

    TrackedAnimeEntry addAnime(UUID userId, AddAnimeCommand command);

    record AddAnimeCommand(
            UUID animeId,
            WatchStatus status,
            Integer score,
            String notes
    ) {
    }

    record TrackedAnimeEntry(
            AnimeEntry entry,
            Anime anime,
            boolean includeNotes
    ) {
    }
}
