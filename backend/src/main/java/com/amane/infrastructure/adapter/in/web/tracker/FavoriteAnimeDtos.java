package com.amane.infrastructure.adapter.in.web.tracker;

import com.amane.domain.model.Anime;
import com.amane.infrastructure.adapter.in.web.catalog.CatalogDtos.AnimeSummaryResponse;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/**
 * REST DTOs matching openapi.yaml Favorites showcase schemas (F-PRF-002, RN-046, ADR-013).
 */
public final class FavoriteAnimeDtos {

    private FavoriteAnimeDtos() {
    }

    public record UpdateFavoriteAnimesRequest(
            @NotNull(message = "animeIds is required")
            List<UUID> animeIds
    ) {
    }

    public record FavoriteAnimesResponse(
            List<AnimeSummaryResponse> items
    ) {
        public static FavoriteAnimesResponse from(List<Anime> animes) {
            return new FavoriteAnimesResponse(
                    animes.stream().map(AnimeSummaryResponse::from).toList()
            );
        }
    }
}
