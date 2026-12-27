-- =============================================================================
-- Amane — Phase 4 Migration: Idempotent Sequel Alert Deliveries & Top Amane Index
-- Traceability: ADR-009, F-NOT-001, RN-017, RN-043, ADR-004, ADR-005
-- =============================================================================

CREATE TABLE sequel_alert_deliveries (
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    sequel_anime_id UUID NOT NULL REFERENCES animes(id) ON DELETE CASCADE,
    alert_stage     VARCHAR(16) NOT NULL
        CHECK (alert_stage IN ('ANNOUNCED', 'AIRING')),
    notified_at     TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, sequel_anime_id, alert_stage)
);

CREATE INDEX idx_sequel_alert_deliveries_sequel ON sequel_alert_deliveries (sequel_anime_id, alert_stage);

CREATE INDEX idx_anime_metrics_amane_score
    ON anime_metrics (amane_score DESC NULLS LAST, amane_score_count DESC)
    WHERE amane_score IS NOT NULL;
