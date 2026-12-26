package com.amane.domain.port.in.tracker;

import com.amane.domain.port.in.tracker.AddAnimeToListUseCase.TrackedAnimeEntry;
import java.util.UUID;

/**
 * Starts or cancels an active rewatch on a completed anime entry (F-TRK-004, RN-011, RN-028, RN-035).
 */
public interface ManageRewatchUseCase {

    TrackedAnimeEntry startRewatch(UUID userId, UUID animeId);

    TrackedAnimeEntry cancelRewatch(UUID userId, UUID animeId);
}
