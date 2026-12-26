package com.amane.infrastructure.adapter.out.persistence.entity;

import com.amane.domain.model.AiringStatus;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.AnimeSeason;
import com.amane.domain.model.CatalogStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "animes")
public class AnimeJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "canonical_title", nullable = false, length = 255)
    private String canonicalTitle;

    @Enumerated(EnumType.STRING)
    @Column(name = "format", nullable = false, length = 16)
    private AnimeFormat format;

    @Column(name = "total_episodes")
    private Integer totalEpisodes;

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    @Enumerated(EnumType.STRING)
    @Column(name = "airing_status", nullable = false, length = 20)
    private AiringStatus airingStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "season", length = 10)
    private AnimeSeason season;

    @Column(name = "season_year")
    private Short seasonYear;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "cover_image_url", length = 512)
    private String coverImageUrl;

    @Column(name = "global_score", precision = 4, scale = 2)
    private BigDecimal globalScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "catalog_status", nullable = false, length = 16)
    private CatalogStatus catalogStatus;

    @Column(name = "last_synced_at", nullable = false)
    private Instant lastSyncedAt;

    protected AnimeJpaEntity() {
    }

    public AnimeJpaEntity(
            UUID id,
            String canonicalTitle,
            AnimeFormat format,
            Integer totalEpisodes,
            Integer durationMinutes,
            AiringStatus airingStatus,
            AnimeSeason season,
            Short seasonYear,
            LocalDate startDate,
            String coverImageUrl,
            BigDecimal globalScore,
            CatalogStatus catalogStatus,
            Instant lastSyncedAt
    ) {
        this.id = id;
        this.canonicalTitle = canonicalTitle;
        this.format = format;
        this.totalEpisodes = totalEpisodes;
        this.durationMinutes = durationMinutes;
        this.airingStatus = airingStatus;
        this.season = season;
        this.seasonYear = seasonYear;
        this.startDate = startDate;
        this.coverImageUrl = coverImageUrl;
        this.globalScore = globalScore;
        this.catalogStatus = catalogStatus;
        this.lastSyncedAt = lastSyncedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getCanonicalTitle() {
        return canonicalTitle;
    }

    public AnimeFormat getFormat() {
        return format;
    }

    public Integer getTotalEpisodes() {
        return totalEpisodes;
    }

    public Integer getDurationMinutes() {
        return durationMinutes;
    }

    public AiringStatus getAiringStatus() {
        return airingStatus;
    }

    public AnimeSeason getSeason() {
        return season;
    }

    public Short getSeasonYear() {
        return seasonYear;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public String getCoverImageUrl() {
        return coverImageUrl;
    }

    public BigDecimal getGlobalScore() {
        return globalScore;
    }

    public CatalogStatus getCatalogStatus() {
        return catalogStatus;
    }

    public Instant getLastSyncedAt() {
        return lastSyncedAt;
    }
}
