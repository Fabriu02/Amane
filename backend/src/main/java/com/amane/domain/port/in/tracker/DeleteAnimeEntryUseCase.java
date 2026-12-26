package com.amane.domain.port.in.tracker;

import java.util.UUID;

/**
 * Removes an anime entry from the user's personal list (F-TRK-007, RN-026).
 */
public interface DeleteAnimeEntryUseCase {

    void deleteEntry(UUID userId, UUID animeId);
}
