package com.amane.domain.port.out;

import com.amane.domain.model.DiscordLinkToken;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for ephemeral Discord account link tokens (ADR-010, F-BOT-001, RN-015).
 */
public interface DiscordLinkTokenRepositoryPort {

    DiscordLinkToken save(DiscordLinkToken token);

    Optional<DiscordLinkToken> findByTokenHash(String tokenHash);

    void consumeActiveTokensByUserId(UUID userId, Instant consumedAt);
}
