package com.amane.infrastructure.adapter.out.persistence.repository;

import com.amane.infrastructure.adapter.out.persistence.entity.DiscordLinkTokenJpaEntity;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DiscordLinkTokenJpaRepository extends JpaRepository<DiscordLinkTokenJpaEntity, UUID> {

    Optional<DiscordLinkTokenJpaEntity> findByTokenHash(String tokenHash);

    @Modifying
    @Query("UPDATE DiscordLinkTokenJpaEntity t SET t.consumedAt = :consumedAt "
            + "WHERE t.userId = :userId AND t.consumedAt IS NULL")
    int consumeActiveTokensByUserId(@Param("userId") UUID userId, @Param("consumedAt") Instant consumedAt);
}
