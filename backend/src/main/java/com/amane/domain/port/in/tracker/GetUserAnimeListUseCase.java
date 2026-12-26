package com.amane.domain.port.in.tracker;

import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase.TrackedAnimeEntry;
import java.util.List;
import java.util.UUID;

/**
 * Queries the authenticated user's own list or another user's list enforcing PrivacyPolicy (F-TRK-006, RN-024..025, RN-031).
 */
public interface GetUserAnimeListUseCase {

    AnimeEntryPageResult getMyList(UUID userId, WatchStatus status, int page, int size);

    AnimeEntryPageResult getUserList(UUID viewerId, String targetUsername, WatchStatus status, int page, int size);

    record AnimeEntryPageResult(
            List<TrackedAnimeEntry> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}
