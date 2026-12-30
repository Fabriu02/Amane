package com.amane.infrastructure.adapter.out.persistence;

import com.amane.domain.model.DiscordLinkToken;
import com.amane.domain.port.out.DiscordLinkTokenRepositoryPort;
import com.amane.infrastructure.adapter.out.persistence.entity.DiscordLinkTokenJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.DiscordLinkTokenJpaRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * JPA persistence adapter for ephemeral Discord account link tokens (ADR-010, F-BOT-001).
 */
@Component
public class DiscordLinkTokenPersistenceAdapter implements DiscordLinkTokenRepositoryPort {

    private final DiscordLinkTokenJpaRepository discordLinkTokenJpaRepository;

    public DiscordLinkTokenPersistenceAdapter(DiscordLinkTokenJpaRepository discordLinkTokenJpaRepository) {
        this.discordLinkTokenJpaRepository = discordLinkTokenJpaRepository;
    }

    @Override
    public DiscordLinkToken save(DiscordLinkToken token) {
        DiscordLinkTokenJpaEntity entity = new DiscordLinkTokenJpaEntity(
                token.id(),
                token.userId(),
                token.tokenHash(),
                token.expiresAt(),
                token.consumedAt(),
                token.createdAt()
        );
        DiscordLinkTokenJpaEntity saved = discordLinkTokenJpaRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public Optional<DiscordLinkToken> findByTokenHash(String tokenHash) {
        return discordLinkTokenJpaRepository.findByTokenHash(tokenHash).map(this::toDomain);
    }

    @Override
    public void consumeActiveTokensByUserId(UUID userId, Instant consumedAt) {
        discordLinkTokenJpaRepository.consumeActiveTokensByUserId(userId, consumedAt);
    }

    private DiscordLinkToken toDomain(DiscordLinkTokenJpaEntity entity) {
        return new DiscordLinkToken(
                entity.getId(),
                entity.getUserId(),
                entity.getTokenHash(),
                entity.getExpiresAt(),
                entity.getConsumedAt(),
                entity.getCreatedAt()
        );
    }
}
