package com.amane.infrastructure.adapter.out.persistence.entity;

import com.amane.domain.model.WatchStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "anime_entries")
public class AnimeEntryJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "anime_id", nullable = false, updatable = false)
    private UUID animeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private WatchStatus status;

    @Column(name = "episodes_watched", nullable = false)
    private int episodesWatched;

    @Column(name = "rewatch_count", nullable = false)
    private int rewatchCount;

    @Column(name = "rewatch_active", nullable = false)
    private boolean rewatchActive;

    @Column(name = "score")
    private Short score;

    @Column(name = "notes", length = 500)
    private String notes;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AnimeEntryJpaEntity() {
    }

    public AnimeEntryJpaEntity(
            UUID id,
            UUID userId,
            UUID animeId,
            WatchStatus status,
            int episodesWatched,
            int rewatchCount,
            boolean rewatchActive,
            Short score,
            String notes,
            long version,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = id;
        this.userId = userId;
        this.animeId = animeId;
        this.status = status;
        this.episodesWatched = episodesWatched;
        this.rewatchCount = rewatchCount;
        this.rewatchActive = rewatchActive;
        this.score = score;
        this.notes = notes;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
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

    public Short getScore() {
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
