package com.amane.infrastructure.adapter.in.web.episodes;

import com.amane.domain.model.AccountStatus;
import com.amane.domain.port.in.tracker.GetAnimeEpisodesUseCase;
import com.amane.domain.port.in.tracker.ManageAnimeEpisodeRatingUseCase;
import com.amane.infrastructure.adapter.in.web.episodes.EpisodeDtos.EpisodeItemResponse;
import com.amane.infrastructure.adapter.in.web.episodes.EpisodeDtos.EpisodesOverviewResponse;
import com.amane.infrastructure.adapter.in.web.episodes.EpisodeDtos.RateEpisodeRequest;
import com.amane.infrastructure.adapter.in.web.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter for the hybrid episode catalog heatmap and per-episode community ratings
 * (F-TRK-008..009, RN-044..045, ADR-012).
 */
@RestController
@RequestMapping("/api/v1/animes/{animeId}/episodes")
public class EpisodeController {

    private final GetAnimeEpisodesUseCase getAnimeEpisodesUseCase;
    private final ManageAnimeEpisodeRatingUseCase manageAnimeEpisodeRatingUseCase;

    public EpisodeController(
            GetAnimeEpisodesUseCase getAnimeEpisodesUseCase,
            ManageAnimeEpisodeRatingUseCase manageAnimeEpisodeRatingUseCase
    ) {
        this.getAnimeEpisodesUseCase = getAnimeEpisodesUseCase;
        this.manageAnimeEpisodeRatingUseCase = manageAnimeEpisodeRatingUseCase;
    }

    @GetMapping
    public ResponseEntity<EpisodesOverviewResponse> getAnimeEpisodes(
            @PathVariable UUID animeId,
            @RequestAttribute(name = AuthenticatedUser.REQUEST_ATTRIBUTE, required = false)
            AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size
    ) {
        UUID viewerId = currentUser != null && currentUser.accountStatus() == AccountStatus.ACTIVE
                ? currentUser.userId()
                : null;
        return ResponseEntity.ok(EpisodesOverviewResponse.from(
                getAnimeEpisodesUseCase.getAnimeEpisodes(animeId, viewerId, page, size)
        ));
    }

    @PutMapping("/{episodeNumber}/rating")
    public ResponseEntity<EpisodeItemResponse> rateAnimeEpisode(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID animeId,
            @PathVariable @Min(1) int episodeNumber,
            @Valid @RequestBody RateEpisodeRequest request
    ) {
        return ResponseEntity.ok(EpisodeItemResponse.from(
                manageAnimeEpisodeRatingUseCase.rateEpisode(
                        currentUser.userId(),
                        animeId,
                        episodeNumber,
                        request.score()
                )
        ));
    }

    @DeleteMapping("/{episodeNumber}/rating")
    public ResponseEntity<EpisodeItemResponse> deleteAnimeEpisodeRating(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID animeId,
            @PathVariable @Min(1) int episodeNumber
    ) {
        return ResponseEntity.ok(EpisodeItemResponse.from(
                manageAnimeEpisodeRatingUseCase.deleteEpisodeRating(
                        currentUser.userId(),
                        animeId,
                        episodeNumber
                )
        ));
    }
}
