package com.amane.domain.port.out;

import com.amane.domain.model.UserBlock;
import java.util.List;
import java.util.UUID;

/**
 * Persistence port for silent unilateral user blocks (ADR-005, RN-031).
 */
public interface UserBlockRepositoryPort {

    boolean existsByBlockerAndBlocked(UUID blockerId, UUID blockedId);

    UserBlock save(UserBlock block);

    void deleteByBlockerAndBlocked(UUID blockerId, UUID blockedId);

    List<UserBlock> findByBlockerId(UUID blockerId);
}
