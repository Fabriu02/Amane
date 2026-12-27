package com.amane.infrastructure.adapter.out.persistence.repository;

import com.amane.domain.model.WatchStatus;
import com.amane.infrastructure.adapter.out.persistence.entity.AnimeEntryJpaEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnimeEntryJpaRepository extends JpaRepository<AnimeEntryJpaEntity, UUID> {

    boolean existsByUserIdAndAnimeId(UUID userId, UUID animeId);

    Optional<AnimeEntryJpaEntity> findByUserIdAndAnimeId(UUID userId, UUID animeId);

    void deleteByUserIdAndAnimeId(UUID userId, UUID animeId);

    Page<AnimeEntryJpaEntity> findByUserIdOrderByUpdatedAtDesc(UUID userId, Pageable pageable);

    java.util.List<AnimeEntryJpaEntity> findAllByUserId(UUID userId);

    Page<AnimeEntryJpaEntity> findByUserIdAndStatusOrderByUpdatedAtDesc(
            UUID userId,
            WatchStatus status,
            Pageable pageable
    );
}
