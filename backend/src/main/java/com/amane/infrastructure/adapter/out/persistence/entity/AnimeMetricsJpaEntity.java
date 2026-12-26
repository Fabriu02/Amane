package com.amane.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "anime_metrics")
public class AnimeMetricsJpaEntity {

    @Id
    @Column(name = "anime_id", nullable = false, updatable = false)
    private UUID animeId;

    @Column(name = "completed_count", nullable = false)
    private int completedCount;

    @Column(name = "rewatched_count", nullable = false)
    private int rewatchedCount;

    @Column(name = "rewatch_index", precision = 5, scale = 2)
    private BigDecimal rewatchIndex;

    @Column(name = "amane_score", precision = 4, scale = 2)
    private BigDecimal amaneScore;

    @Column(name = "amane_score_count", nullable = false)
    private int amaneScoreCount;

    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    protected AnimeMetricsJpaEntity() {
    }

    public UUID getAnimeId() {
        return animeId;
    }

    public int getCompletedCount() {
        return completedCount;
    }

    public int getRewatchedCount() {
        return rewatchedCount;
    }

    public BigDecimal getRewatchIndex() {
        return rewatchIndex;
    }

    public BigDecimal getAmaneScore() {
        return amaneScore;
    }

    public int getAmaneScoreCount() {
        return amaneScoreCount;
    }

    public Instant getCalculatedAt() {
        return calculatedAt;
    }
}
