package com.amane.domain.port.in.catalog;

import com.amane.domain.model.Anime;
import com.amane.domain.model.RelationType;
import java.util.List;
import java.util.UUID;

/**
 * Retrieves the personalized multiformat sequel/movie/OVA alert feed for followed animes (F-NOT-001, RN-043).
 */
public interface GetSequelFeedUseCase {

    SequelAlertPageResult getSequelAlerts(UUID userId, int page, int size);

    record SequelAlertView(
            Anime followedAnime,
            Anime sequelAnime,
            RelationType relationType
    ) {
    }

    record SequelAlertPageResult(
            List<SequelAlertView> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}
