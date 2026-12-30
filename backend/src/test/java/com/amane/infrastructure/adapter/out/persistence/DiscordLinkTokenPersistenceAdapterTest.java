package com.amane.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.amane.domain.model.DiscordLinkToken;
import com.amane.infrastructure.adapter.out.persistence.entity.DiscordLinkTokenJpaEntity;
import com.amane.infrastructure.adapter.out.persistence.repository.DiscordLinkTokenJpaRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DiscordLinkTokenPersistenceAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");

    private DiscordLinkTokenJpaRepository repository;
    private DiscordLinkTokenPersistenceAdapter adapter;

    @BeforeEach
    void setUp() {
        repository = mock(DiscordLinkTokenJpaRepository.class);
        adapter = new DiscordLinkTokenPersistenceAdapter(repository);
    }

    @Test
    void savesAndFindsTokensByHash() {
        UUID id = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String hash = "a".repeat(64);
        DiscordLinkToken token = new DiscordLinkToken(id, userId, hash, NOW.plusSeconds(600), null, NOW);
        DiscordLinkTokenJpaEntity entity = new DiscordLinkTokenJpaEntity(
                id, userId, hash, NOW.plusSeconds(600), null, NOW);
        when(repository.save(any(DiscordLinkTokenJpaEntity.class))).thenReturn(entity);
        when(repository.findByTokenHash(hash)).thenReturn(Optional.of(entity));

        DiscordLinkToken saved = adapter.save(token);

        assertThat(saved.id()).isEqualTo(id);
        assertThat(saved.userId()).isEqualTo(userId);
        assertThat(saved.tokenHash()).isEqualTo(hash);
        assertThat(saved.expiresAt()).isEqualTo(NOW.plusSeconds(600));
        assertThat(saved.consumedAt()).isNull();

        assertThat(adapter.findByTokenHash(hash)).contains(token);
        assertThat(adapter.findByTokenHash("missing")).isEmpty();
    }

    @Test
    void consumesActiveTokensByUser() {
        UUID userId = UUID.randomUUID();

        adapter.consumeActiveTokensByUserId(userId, NOW);

        verify(repository).consumeActiveTokensByUserId(userId, NOW);
    }
}
