package com.amane.infrastructure.adapter.out.persistence.repository;

import com.amane.infrastructure.adapter.out.persistence.entity.AnimeMetricsJpaEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnimeMetricsJpaRepository extends JpaRepository<AnimeMetricsJpaEntity, UUID> {
}
