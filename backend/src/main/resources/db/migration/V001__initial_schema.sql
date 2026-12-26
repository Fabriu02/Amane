-- =============================================================================
-- Amane — Initial Relational Schema (PostgreSQL 16+, Strict 3NF — ADR-005)
-- Traceability: RN-001..RN-043, ADR-001..ADR-005
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- -----------------------------------------------------------------------------
-- 1. Identity, Privacy & Notifications (RN-013..025)
-- -----------------------------------------------------------------------------
CREATE TABLE users (
    id                      UUID PRIMARY KEY,
    username                VARCHAR(20),
    email                   VARCHAR(255),
    account_status          VARCHAR(24) NOT NULL
        CHECK (account_status IN ('PENDING_ONBOARDING', 'ACTIVE', 'PENDING_DELETION', 'DELETED')),
    bio                     VARCHAR(250),
    list_visibility         VARCHAR(16) NOT NULL DEFAULT 'PUBLIC'
        CHECK (list_visibility IN ('PUBLIC', 'FRIENDS_ONLY', 'PRIVATE')),
    notes_visibility        VARCHAR(16) NOT NULL DEFAULT 'PRIVATE'
        CHECK (notes_visibility IN ('PUBLIC', 'FRIENDS_ONLY', 'PRIVATE')),
    created_at              TIMESTAMPTZ NOT NULL,
    last_login_at           TIMESTAMPTZ,
    scheduled_deletion_at   TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_users_username_lower
    ON users (LOWER(username))
    WHERE username IS NOT NULL;

CREATE TABLE user_identities (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    auth_provider   VARCHAR(32) NOT NULL,
    external_id     VARCHAR(255) NOT NULL,
    linked_at       TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_user_identities_provider_external UNIQUE (auth_provider, external_id)
);

CREATE INDEX idx_user_identities_user_id ON user_identities (user_id);

CREATE TABLE notification_preferences (
    user_id                 UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    email_recommendations   BOOLEAN NOT NULL DEFAULT FALSE,
    email_friend_requests   BOOLEAN NOT NULL DEFAULT FALSE,
    email_sequels           BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at              TIMESTAMPTZ NOT NULL
);

CREATE TABLE notifications (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type        VARCHAR(32) NOT NULL
        CHECK (type IN ('FRIEND_REQUEST_RECEIVED', 'FRIEND_REQUEST_ACCEPTED', 'RECOMMENDATION_RECEIVED', 'SEQUEL_AIRING_ALERT')),
    title       VARCHAR(80) NOT NULL,
    message     VARCHAR(280) NOT NULL,
    action_url  VARCHAR(255) NOT NULL,
    is_read     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_notifications_user_read_created
    ON notifications (user_id, is_read, created_at DESC);

-- -----------------------------------------------------------------------------
-- 2. Anime Catalog (Normalized 3NF — ADR-001..005, RN-039..043)
-- -----------------------------------------------------------------------------
CREATE TABLE animes (
    id                  UUID PRIMARY KEY,
    canonical_title     VARCHAR(255) NOT NULL,
    format              VARCHAR(16) NOT NULL
        CHECK (format IN ('TV', 'MOVIE', 'OVA', 'ONA', 'SPECIAL')),
    total_episodes      INTEGER CHECK (total_episodes > 0),
    duration_minutes    INTEGER CHECK (duration_minutes > 0),
    airing_status       VARCHAR(20) NOT NULL
        CHECK (airing_status IN ('AIRING', 'FINISHED', 'NOT_YET_AIRED')),
    season              VARCHAR(10)
        CHECK (season IS NULL OR season IN ('WINTER', 'SPRING', 'SUMMER', 'FALL')),
    season_year         SMALLINT CHECK (season_year IS NULL OR (season_year BETWEEN 1900 AND 3000)),
    start_date          DATE,
    cover_image_url     VARCHAR(512),
    global_score        NUMERIC(4,2) CHECK (global_score IS NULL OR (global_score >= 0 AND global_score <= 10)),
    catalog_status      VARCHAR(16) NOT NULL DEFAULT 'LINKED'
        CHECK (catalog_status IN ('LINKED', 'UNLINKED')),
    last_synced_at      TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_animes_airing_status_synced ON animes (airing_status, last_synced_at);
CREATE INDEX idx_animes_season_year ON animes (season_year, season);

CREATE TABLE anime_external_ids (
    id          UUID PRIMARY KEY,
    anime_id    UUID NOT NULL REFERENCES animes(id) ON DELETE CASCADE,
    provider    VARCHAR(24) NOT NULL,
    external_id VARCHAR(64) NOT NULL,
    synced_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_anime_external_ids_provider_external UNIQUE (provider, external_id)
);

CREATE INDEX idx_anime_external_ids_anime_provider ON anime_external_ids (anime_id, provider);

CREATE TABLE anime_titles (
    id              UUID PRIMARY KEY,
    anime_id        UUID NOT NULL REFERENCES animes(id) ON DELETE CASCADE,
    title           VARCHAR(300) NOT NULL,
    title_type      VARCHAR(16) NOT NULL
        CHECK (title_type IN ('ROMAJI', 'ENGLISH', 'NATIVE', 'SYNONYM')),
    language_code   VARCHAR(8),
    CONSTRAINT uq_anime_titles_anime_type_title UNIQUE (anime_id, title_type, title)
);

CREATE INDEX idx_anime_titles_title_trgm ON anime_titles USING GIN (title gin_trgm_ops);

CREATE TABLE genres (
    id      UUID PRIMARY KEY,
    name    VARCHAR(64) NOT NULL UNIQUE
);

CREATE TABLE anime_genres (
    anime_id    UUID NOT NULL REFERENCES animes(id) ON DELETE CASCADE,
    genre_id    UUID NOT NULL REFERENCES genres(id),
    PRIMARY KEY (anime_id, genre_id)
);

CREATE INDEX idx_anime_genres_genre_id ON anime_genres (genre_id);

CREATE TABLE studios (
    id      UUID PRIMARY KEY,
    name    VARCHAR(120) NOT NULL UNIQUE
);

CREATE TABLE anime_studios (
    anime_id    UUID NOT NULL REFERENCES animes(id) ON DELETE CASCADE,
    studio_id   UUID NOT NULL REFERENCES studios(id),
    PRIMARY KEY (anime_id, studio_id)
);

CREATE INDEX idx_anime_studios_studio_id ON anime_studios (studio_id);

CREATE TABLE anime_relations (
    source_anime_id UUID NOT NULL REFERENCES animes(id) ON DELETE CASCADE,
    target_anime_id UUID NOT NULL REFERENCES animes(id) ON DELETE CASCADE,
    relation_type   VARCHAR(20) NOT NULL
        CHECK (relation_type IN ('SEQUEL', 'PREQUEL', 'SPIN_OFF', 'SIDE_STORY')),
    PRIMARY KEY (source_anime_id, target_anime_id, relation_type),
    CONSTRAINT chk_anime_relations_not_self CHECK (source_anime_id <> target_anime_id)
);

CREATE TABLE anime_metrics (
    anime_id            UUID PRIMARY KEY REFERENCES animes(id) ON DELETE CASCADE,
    completed_count     INTEGER NOT NULL DEFAULT 0 CHECK (completed_count >= 0),
    rewatched_count     INTEGER NOT NULL DEFAULT 0 CHECK (rewatched_count >= 0),
    rewatch_index       NUMERIC(5,2) CHECK (rewatch_index IS NULL OR (rewatch_index >= 0 AND rewatch_index <= 100)),
    amane_score         NUMERIC(4,2) CHECK (amane_score IS NULL OR (amane_score >= 1 AND amane_score <= 10)),
    amane_score_count   INTEGER NOT NULL DEFAULT 0 CHECK (amane_score_count >= 0),
    calculated_at       TIMESTAMPTZ NOT NULL
);

-- -----------------------------------------------------------------------------
-- 3. Personal Tracker (RN-001..004, RN-011, RN-026..028, RN-035, RN-039..042)
-- -----------------------------------------------------------------------------
CREATE TABLE anime_entries (
    id                  UUID PRIMARY KEY,
    user_id             UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    anime_id            UUID NOT NULL REFERENCES animes(id),
    status              VARCHAR(16) NOT NULL
        CHECK (status IN ('PLANNING', 'WATCHING', 'COMPLETED', 'ON_HOLD', 'DROPPED')),
    episodes_watched    INTEGER NOT NULL DEFAULT 0 CHECK (episodes_watched >= 0),
    rewatch_count       INTEGER NOT NULL DEFAULT 0 CHECK (rewatch_count >= 0),
    rewatch_active      BOOLEAN NOT NULL DEFAULT FALSE,
    score               SMALLINT CHECK (score IS NULL OR (score BETWEEN 1 AND 10)),
    notes               VARCHAR(500),
    version             BIGINT NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_anime_entries_user_anime UNIQUE (user_id, anime_id)
);

CREATE INDEX idx_anime_entries_user_status_updated ON anime_entries (user_id, status, updated_at DESC);
CREATE INDEX idx_anime_entries_user_score ON anime_entries (user_id, score) WHERE score IS NOT NULL;

-- -----------------------------------------------------------------------------
-- 4. Social, Recommendations & Blocks (RN-005..009, RN-022, RN-029..033)
-- -----------------------------------------------------------------------------
CREATE TABLE friendships (
    id              UUID PRIMARY KEY,
    requester_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    addressee_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status          VARCHAR(16) NOT NULL
        CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED')),
    created_at      TIMESTAMPTZ NOT NULL,
    resolved_at     TIMESTAMPTZ,
    CONSTRAINT chk_friendships_not_self CHECK (requester_id <> addressee_id)
);

CREATE UNIQUE INDEX uq_friendships_active_pair
    ON friendships (LEAST(requester_id, addressee_id), GREATEST(requester_id, addressee_id))
    WHERE status IN ('PENDING', 'ACCEPTED');

CREATE INDEX idx_friendships_requester_created ON friendships (requester_id, created_at DESC);
CREATE INDEX idx_friendships_cooldown ON friendships (requester_id, addressee_id, resolved_at DESC);

CREATE TABLE recommendations (
    id              UUID PRIMARY KEY,
    sender_id       UUID REFERENCES users(id) ON DELETE SET NULL,
    recipient_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    anime_id        UUID NOT NULL REFERENCES animes(id),
    reason          VARCHAR(280) NOT NULL CHECK (char_length(reason) BETWEEN 10 AND 280),
    status          VARCHAR(16) NOT NULL
        CHECK (status IN ('PENDING', 'ACCEPTED', 'DISMISSED')),
    sent_at         TIMESTAMPTZ NOT NULL,
    resolved_at     TIMESTAMPTZ,
    CONSTRAINT chk_recommendations_not_self CHECK (sender_id IS NULL OR sender_id <> recipient_id)
);

CREATE UNIQUE INDEX uq_recommendations_pending_recipient_anime
    ON recommendations (recipient_id, anime_id)
    WHERE status = 'PENDING';

CREATE INDEX idx_recommendations_sender_sent_at ON recommendations (sender_id, sent_at DESC);
CREATE INDEX idx_recommendations_pending_pair
    ON recommendations (sender_id, recipient_id)
    WHERE status = 'PENDING';

CREATE TABLE user_blocks (
    id          UUID PRIMARY KEY,
    blocker_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    blocked_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_user_blocks_pair UNIQUE (blocker_id, blocked_id),
    CONSTRAINT chk_user_blocks_not_self CHECK (blocker_id <> blocked_id)
);
