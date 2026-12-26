package com.amane.infrastructure.adapter.out.persistence.repository;

import com.amane.infrastructure.adapter.out.persistence.entity.AnimeExternalIdJpaEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnimeExternalIdJpaRepository extends JpaRepository<AnimeExternalIdJpaEntity, UUID> {

    Optional<AnimeExternalIdJpaEntity> findByProviderAndExternalId(String provider, String externalId);

    List<AnimeExternalIdJpaEntity> findByAnimeId(UUID animeId);
}
