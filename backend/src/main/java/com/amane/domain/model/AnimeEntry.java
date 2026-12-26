package com.amane.domain.model;

import com.amane.domain.exception.DomainRuleViolationException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain aggregate representing a user's personal tracker entry for an anime.
 * Enforces RN-001..004, RN-011, RN-027..028, RN-035, RN-039..042.
 */
public class AnimeEntry {

    public static final int MIN_SCORE = 1;
    public static final int MAX_SCORE = 10;
    public static final int MAX_NOTES_LENGTH = 500;

    private final UUID id;
    private final UUID userId;
    private final UUID animeId;
    private WatchStatus status;
    private int episodesWatched;
    private int rewatchCount;
    private boolean rewatchActive;
    private Integer score;
    private String notes;
    private final long version;
    private final Instant createdAt;
    private Instant updatedAt;

    public AnimeEntry(
            UUID id,
            UUID userId,
            UUID animeId,
            WatchStatus status,
            int episodesWatched,
            int rewatchCount,
            boolean rewatchActive,
            Integer score,
            String notes,
            long version,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.animeId = Objects.requireNonNull(animeId, "animeId must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.episodesWatched = episodesWatched;
        this.rewatchCount = rewatchCount;
        this.rewatchActive = rewatchActive;
        this.score = score;
        this.notes = notes;
        this.version = version;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    /**
     * Creates a new AnimeEntry enforcing RN-004, RN-040, and RN-042 (movies / 1-ep completed preload).
     */
    public static AnimeEntry create(
            UUID id,
            UUID userId,
            Anime anime,
            WatchStatus initialStatus,
            Integer score,
            String notes,
            Instant now
    ) {
        Objects.requireNonNull(anime, "anime must not be null");
        Objects.requireNonNull(initialStatus, "initialStatus must not be null");
        Objects.requireNonNull(now, "now must not be null");

        validateScore(score);
        validateNotes(notes);

        int initialEpisodes = 0;
        if (initialStatus == WatchStatus.COMPLETED) {
            ensureCompletable(anime);
            // RN-042 & consistency: completing a finished anime sets episodesWatched to totalEpisodes (1 for movies/1-ep)
            initialEpisodes = anime.totalEpisodes();
        }

        return new AnimeEntry(
                id,
                userId,
                anime.id(),
                initialStatus,
                initialEpisodes,
                0,
                false,
                score,
                notes,
                0L,
                now,
                now
        );
    }

    /**
     * Updates status, score, and/or private notes (RN-004, RN-011, RN-040).
     */
    public void updateDetails(
            Anime anime,
            WatchStatus newStatus,
            boolean updateScore,
            Integer newScore,
            boolean updateNotes,
            String newNotes,
            Instant now
    ) {
        Objects.requireNonNull(anime, "anime must not be null");
        Objects.requireNonNull(now, "now must not be null");

        if (updateScore) {
            validateScore(newScore);
            this.score = newScore;
        }
        if (updateNotes) {
            validateNotes(newNotes);
            this.notes = newNotes;
        }
        if (newStatus != null) {
            if (newStatus == WatchStatus.COMPLETED) {
                ensureCompletable(anime);
                this.status = WatchStatus.COMPLETED;
                this.episodesWatched = anime.totalEpisodes();
                if (this.rewatchActive) {
                    this.rewatchActive = false;
                    this.rewatchCount++;
                }
            } else {
                this.status = newStatus;
            }
        }
        this.updatedAt = now;
    }

    /**
     * Applies episode progress (+1, -1, or explicit SET) enforcing RN-002, RN-003, RN-011, RN-027, RN-039..042.
     */
    public void applyProgress(Anime anime, ProgressMode mode, Integer explicitEpisodes, Instant now) {
        Objects.requireNonNull(anime, "anime must not be null");
        Objects.requireNonNull(mode, "mode must not be null");
        Objects.requireNonNull(now, "now must not be null");

        int target = switch (mode) {
            case INCREMENT -> this.episodesWatched + 1;
            case DECREMENT -> this.episodesWatched - 1;
            case SET -> {
                if (explicitEpisodes == null) {
                    throw new DomainRuleViolationException(
                            "EPISODES_REQUIRED",
                            "episodesWatched is required when mode is SET."
                    );
                }
                yield explicitEpisodes;
            }
        };

        if (target < 0) {
            throw new DomainRuleViolationException(
                    "INVALID_EPISODE_COUNT",
                    "episodesWatched cannot be negative (RN-002)."
            );
        }

        Integer totalEpisodes = anime.totalEpisodes();
        if (totalEpisodes != null && target > totalEpisodes) {
            throw new DomainRuleViolationException(
                    "EPISODE_LIMIT_EXCEEDED",
                    "episodesWatched (" + target + ") cannot exceed totalEpisodes (" + totalEpisodes + ") (RN-002)."
            );
        }

        this.episodesWatched = target;

        // RN-003, RN-040, RN-042: auto-complete only for FINISHED animes with confirmed totalEpisodes
        if (anime.airingStatus() == AiringStatus.FINISHED
                && totalEpisodes != null
                && target == totalEpisodes) {
            this.status = WatchStatus.COMPLETED;
            if (this.rewatchActive) {
                this.rewatchActive = false;
                this.rewatchCount++;
            }
        } else if (this.status == WatchStatus.COMPLETED
                && totalEpisodes != null
                && target < totalEpisodes) {
            // RN-027: reducing progress below totalEpisodes automatically reverts COMPLETED -> WATCHING
            this.status = WatchStatus.WATCHING;
        } else if (this.status == WatchStatus.PLANNING && target > 0) {
            this.status = WatchStatus.WATCHING;
        }

        this.updatedAt = now;
    }

    /**
     * Starts a rewatch on a COMPLETED anime with a defined episode count (F-TRK-004, RN-011, RN-035).
     */
    public void startRewatch(Anime anime, Instant now) {
        Objects.requireNonNull(anime, "anime must not be null");
        Objects.requireNonNull(now, "now must not be null");

        if (anime.totalEpisodes() == null || anime.airingStatus() != AiringStatus.FINISHED) {
            throw new DomainRuleViolationException(
                    "REWATCH_NOT_ALLOWED",
                    "Rewatch is not allowed on ongoing animes or works without a defined episode count (RN-035)."
            );
        }
        if (this.status != WatchStatus.COMPLETED) {
            throw new DomainRuleViolationException(
                    "REWATCH_REQUIRES_COMPLETED",
                    "Only COMPLETED entries can start a rewatch (RN-011)."
            );
        }
        this.rewatchActive = true;
        this.status = WatchStatus.WATCHING;
        this.episodesWatched = 0;
        this.updatedAt = now;
    }

    /**
     * Cancels an active rewatch, restoring COMPLETED and totalEpisodes without changing rewatchCount (RN-028).
     */
    public void cancelRewatch(Anime anime, Instant now) {
        Objects.requireNonNull(anime, "anime must not be null");
        Objects.requireNonNull(now, "now must not be null");

        if (!this.rewatchActive) {
            throw new DomainRuleViolationException(
                    "NO_ACTIVE_REWATCH",
                    "There is no active rewatch to cancel (RN-028)."
            );
        }
        this.rewatchActive = false;
        this.status = WatchStatus.COMPLETED;
        if (anime.totalEpisodes() != null) {
            this.episodesWatched = anime.totalEpisodes();
        }
        this.updatedAt = now;
    }

    private static void ensureCompletable(Anime anime) {
        if (anime.airingStatus() != AiringStatus.FINISHED || anime.totalEpisodes() == null) {
            throw new DomainRuleViolationException(
                    "COMPLETION_NOT_ALLOWED_WHILE_AIRING",
                    "An anime can only be marked COMPLETED once FINISHED with confirmed totalEpisodes (RN-040)."
            );
        }
    }

    private static void validateScore(Integer score) {
        if (score != null && (score < MIN_SCORE || score > MAX_SCORE)) {
            throw new DomainRuleViolationException(
                    "INVALID_SCORE_RANGE",
                    "Score must be an integer between 1 and 10 (RN-004)."
            );
        }
    }

    private static void validateNotes(String notes) {
        if (notes != null && notes.length() > MAX_NOTES_LENGTH) {
            throw new DomainRuleViolationException(
                    "NOTES_TOO_LONG",
                    "Personal notes must not exceed " + MAX_NOTES_LENGTH + " characters."
            );
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getAnimeId() {
        return animeId;
    }

    public WatchStatus getStatus() {
        return status;
    }

    public int getEpisodesWatched() {
        return episodesWatched;
    }

    public int getRewatchCount() {
        return rewatchCount;
    }

    public boolean isRewatchActive() {
        return rewatchActive;
    }

    public Integer getScore() {
        return score;
    }

    public String getNotes() {
        return notes;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
