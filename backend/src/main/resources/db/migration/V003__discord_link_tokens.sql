-- =============================================================================
-- Amane — Phase 5 Migration: Ephemeral Discord Account Link Tokens (3NF)
-- Traceability: ADR-010, F-BOT-001, RN-014, RN-015
-- =============================================================================

CREATE TABLE discord_link_tokens (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_discord_link_tokens_user_active
    ON discord_link_tokens (user_id, consumed_at, expires_at);

CREATE UNIQUE INDEX uq_user_identities_user_provider
    ON user_identities (user_id, auth_provider);
