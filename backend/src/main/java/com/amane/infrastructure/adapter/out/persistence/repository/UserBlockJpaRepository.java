package com.amane.infrastructure.adapter.out.persistence.repository;

import com.amane.infrastructure.adapter.out.persistence.entity.UserBlockJpaEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserBlockJpaRepository extends JpaRepository<UserBlockJpaEntity, UUID> {

    boolean existsByBlockerIdAndBlockedId(UUID blockerId, UUID blockedId);

    void deleteByBlockerIdAndBlockedId(UUID blockerId, UUID blockedId);

    List<UserBlockJpaEntity> findByBlockerIdOrderByCreatedAtDesc(UUID blockerId);
}
