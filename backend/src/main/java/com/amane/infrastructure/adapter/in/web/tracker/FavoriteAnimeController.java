package com.amane.infrastructure.adapter.in.web.tracker;

import com.amane.domain.port.in.tracker.ManageFavoriteAnimesUseCase;
import com.amane.infrastructure.adapter.in.web.security.AuthenticatedUser;
import com.amane.infrastructure.adapter.in.web.tracker.FavoriteAnimeDtos.FavoriteAnimesResponse;
import com.amane.infrastructure.adapter.in.web.tracker.FavoriteAnimeDtos.UpdateFavoriteAnimesRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter for the authenticated user's curated favorites showcase
 * (GET/PUT /api/v1/me/favorites, F-PRF-002, RN-046, ADR-013).
 */
@RestController
@RequestMapping("/api/v1")
public class FavoriteAnimeController {

    private final ManageFavoriteAnimesUseCase manageFavoriteAnimesUseCase;

    public FavoriteAnimeController(ManageFavoriteAnimesUseCase manageFavoriteAnimesUseCase) {
        this.manageFavoriteAnimesUseCase = manageFavoriteAnimesUseCase;
    }

    @GetMapping("/me/favorites")
    public ResponseEntity<FavoriteAnimesResponse> getMyFavorites(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(FavoriteAnimesResponse.from(
                manageFavoriteAnimesUseCase.getMyFavorites(currentUser.userId())
        ));
    }

    @PutMapping("/me/favorites")
    public ResponseEntity<FavoriteAnimesResponse> updateMyFavorites(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @Valid @RequestBody UpdateFavoriteAnimesRequest request
    ) {
        return ResponseEntity.ok(FavoriteAnimesResponse.from(
                manageFavoriteAnimesUseCase.updateMyFavorites(currentUser.userId(), request.animeIds())
        ));
    }
}
