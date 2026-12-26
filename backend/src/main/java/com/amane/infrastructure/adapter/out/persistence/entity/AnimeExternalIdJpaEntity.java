package com.amane.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "anime_external_ids")
public class AnimeExternalIdJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "anime_id", nullable = false, updatable = false)
    private UUID animeId;

    @Column(name = "provider", nullable = false, length = 24, updatable = false)
    private String provider;

    @Column(name = "external_id", nullable = false, length = 64, updatable = false)
    private String externalId;

    @Column(name = "synced_at", nullable = false)
    private Instant syncedAt;

    protected AnimeExternalIdJpaEntity() {
    }

    public AnimeExternalIdJpaEntity(UUID id, UUID animeId, String provider, String externalId, Instant syncedAt) {
        this.id = id;
        this.animeId = animeId;
        this.provider = provider;
        this.externalId = externalId;
        this.syncedAt = syncedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAnimeId() {
        return animeId;
    }

    public String getProvider() {
        return provider;
    }

    public String getExternalId() {
        return externalId;
    }

    public Instant getSyncedAt() {
        return syncedAt;
    }
}
