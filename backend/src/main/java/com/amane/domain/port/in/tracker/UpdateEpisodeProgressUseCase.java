package com.amane.domain.port.in.tracker;

import com.amane.domain.model.ProgressMode;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase.TrackedAnimeEntry;
import java.util.UUID;

/**
 * Updates entry metadata (status/score/notes) and episode progress (+1/-1/SET) with optimistic locking (F-TRK-003).
 */
public interface UpdateEpisodeProgressUseCase {

    TrackedAnimeEntry updateEntry(UUID userId, UUID animeId, UpdateEntryCommand command);

    TrackedAnimeEntry updateProgress(UUID userId, UUID animeId, ProgressMode mode, Integer episodesWatched);

    record UpdateEntryCommand(
            WatchStatus status,
            boolean updateScore,
            Integer score,
            boolean updateNotes,
            String notes
    ) {
    }
}
