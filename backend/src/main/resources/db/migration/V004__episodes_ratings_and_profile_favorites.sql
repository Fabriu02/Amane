-- =============================================================================
-- Amane — Phase 6 Migration: Hybrid Episodes Catalog, Community Ratings & Favorites
-- Traceability: ADR-012, ADR-013, F-TRK-008..009, RN-044..045
-- =============================================================================

ALTER TABLE animes
    ADD COLUMN episodes_synced_at TIMESTAMPTZ;

CREATE TABLE anime_episodes (
    id              UUID PRIMARY KEY,
    anime_id        UUID NOT NULL REFERENCES animes(id) ON DELETE CASCADE,
    episode_number  INT NOT NULL CHECK (episode_number > 0),
    title           VARCHAR(300),
    romanji_title   VARCHAR(300),
    aired_date      DATE,
    is_filler       BOOLEAN NOT NULL DEFAULT FALSE,
    is_recap        BOOLEAN NOT NULL DEFAULT FALSE,
    external_score  NUMERIC(4,2)
        CHECK (external_score IS NULL OR (external_score >= 1.00 AND external_score <= 10.00)),
    synced_at       TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_anime_episodes_anime_number UNIQUE (anime_id, episode_number)
);

CREATE INDEX idx_anime_episodes_anime_number
    ON anime_episodes (anime_id, episode_number ASC);

CREATE TABLE anime_episode_ratings (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    anime_id        UUID NOT NULL,
    episode_number  INT NOT NULL CHECK (episode_number > 0),
    score           SMALLINT NOT NULL CHECK (score BETWEEN 1 AND 10),
    created_at      TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_episode_ratings_user_anime_ep UNIQUE (user_id, anime_id, episode_number),
    CONSTRAINT fk_episode_ratings_episode
        FOREIGN KEY (anime_id, episode_number)
        REFERENCES anime_episodes(anime_id, episode_number)
        ON DELETE CASCADE
);

CREATE INDEX idx_episode_ratings_anime_ep
    ON anime_episode_ratings (anime_id, episode_number);

CREATE INDEX idx_episode_ratings_user_updated
    ON anime_episode_ratings (user_id, updated_at DESC);

CREATE TABLE user_favorite_animes (
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    anime_id        UUID NOT NULL REFERENCES animes(id) ON DELETE CASCADE,
    display_order   SMALLINT NOT NULL CHECK (display_order BETWEEN 1 AND 5),
    added_at        TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, display_order),
    CONSTRAINT uq_user_favorite_animes_user_anime UNIQUE (user_id, anime_id)
);
