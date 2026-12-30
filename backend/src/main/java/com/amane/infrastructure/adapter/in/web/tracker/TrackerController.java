package com.amane.infrastructure.adapter.in.web.tracker;

import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase.AddAnimeCommand;
import com.amane.domain.port.in.tracker.AddAnimeToListUseCase.TrackedAnimeEntry;
import com.amane.domain.port.in.tracker.DeleteAnimeEntryUseCase;
import com.amane.domain.port.in.tracker.GetPublicUserProfileUseCase;
import com.amane.domain.port.in.tracker.GetUserAnimeListUseCase;
import com.amane.domain.port.in.tracker.ManageRewatchUseCase;
import com.amane.domain.port.in.tracker.UpdateEpisodeProgressUseCase;
import com.amane.domain.port.in.tracker.UpdateEpisodeProgressUseCase.UpdateEntryCommand;
import com.amane.infrastructure.adapter.in.web.security.AuthenticatedUser;
import com.amane.infrastructure.adapter.in.web.tracker.TrackerDtos.AddAnimeEntryRequest;
import com.amane.infrastructure.adapter.in.web.tracker.TrackerDtos.AnimeEntryPageResponse;
import com.amane.infrastructure.adapter.in.web.tracker.TrackerDtos.AnimeEntryResponse;
import com.amane.infrastructure.adapter.in.web.tracker.TrackerDtos.PublicUserProfileResponse;
import com.amane.infrastructure.adapter.in.web.tracker.TrackerDtos.UpdateAnimeEntryRequest;
import com.amane.infrastructure.adapter.in.web.tracker.TrackerDtos.UpdateProgressRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter for Personal Tracker endpoints defined in openapi.yaml (F-TRK-002..007).
 */
@RestController
@RequestMapping("/api/v1")
public class TrackerController {

    private final AddAnimeToListUseCase addAnimeToListUseCase;
    private final UpdateEpisodeProgressUseCase updateEpisodeProgressUseCase;
    private final ManageRewatchUseCase manageRewatchUseCase;
    private final DeleteAnimeEntryUseCase deleteAnimeEntryUseCase;
    private final GetUserAnimeListUseCase getUserAnimeListUseCase;
    private final GetPublicUserProfileUseCase getPublicUserProfileUseCase;

    public TrackerController(
            AddAnimeToListUseCase addAnimeToListUseCase,
            UpdateEpisodeProgressUseCase updateEpisodeProgressUseCase,
            ManageRewatchUseCase manageRewatchUseCase,
            DeleteAnimeEntryUseCase deleteAnimeEntryUseCase,
            GetUserAnimeListUseCase getUserAnimeListUseCase,
            GetPublicUserProfileUseCase getPublicUserProfileUseCase
    ) {
        this.addAnimeToListUseCase = addAnimeToListUseCase;
        this.updateEpisodeProgressUseCase = updateEpisodeProgressUseCase;
        this.manageRewatchUseCase = manageRewatchUseCase;
        this.deleteAnimeEntryUseCase = deleteAnimeEntryUseCase;
        this.getUserAnimeListUseCase = getUserAnimeListUseCase;
        this.getPublicUserProfileUseCase = getPublicUserProfileUseCase;
    }

    @GetMapping("/me/list")
    public ResponseEntity<AnimeEntryPageResponse> getMyAnimeList(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @RequestParam(required = false) WatchStatus status,
            @RequestParam(required = false) @Size(max = 64) String genre,
            @RequestParam(required = false) @Size(min = 1, max = 100) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        return ResponseEntity.ok(AnimeEntryPageResponse.from(
                getUserAnimeListUseCase.getMyList(currentUser.userId(), status, genre, q, page, size)
        ));
    }

    @PostMapping("/me/list")
    public ResponseEntity<AnimeEntryResponse> addAnimeToList(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @Valid @RequestBody AddAnimeEntryRequest request
    ) {
        TrackedAnimeEntry created = addAnimeToListUseCase.addAnime(
                currentUser.userId(),
                new AddAnimeCommand(request.animeId(), request.status(), request.score(), request.notes())
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(AnimeEntryResponse.from(created));
    }

    @PatchMapping("/me/list/{animeId}")
    public ResponseEntity<AnimeEntryResponse> updateAnimeEntry(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID animeId,
            @Valid @RequestBody UpdateAnimeEntryRequest request
    ) {
        TrackedAnimeEntry updated = updateEpisodeProgressUseCase.updateEntry(
                currentUser.userId(),
                animeId,
                new UpdateEntryCommand(
                        request.getStatus(),
                        request.isScoreProvided(),
                        request.getScore(),
                        request.isNotesProvided(),
                        request.getNotes()
                )
        );
        return ResponseEntity.ok(AnimeEntryResponse.from(updated));
    }

    @DeleteMapping("/me/list/{animeId}")
    public ResponseEntity<Void> deleteAnimeEntry(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID animeId
    ) {
        deleteAnimeEntryUseCase.deleteEntry(currentUser.userId(), animeId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/me/list/{animeId}/progress")
    public ResponseEntity<AnimeEntryResponse> updateEpisodeProgress(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID animeId,
            @Valid @RequestBody UpdateProgressRequest request
    ) {
        TrackedAnimeEntry updated = updateEpisodeProgressUseCase.updateProgress(
                currentUser.userId(),
                animeId,
                request.mode(),
                request.episodesWatched()
        );
        return ResponseEntity.ok(AnimeEntryResponse.from(updated));
    }

    @PostMapping("/me/list/{animeId}/rewatch")
    public ResponseEntity<AnimeEntryResponse> startRewatch(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID animeId
    ) {
        TrackedAnimeEntry updated = manageRewatchUseCase.startRewatch(currentUser.userId(), animeId);
        return ResponseEntity.ok(AnimeEntryResponse.from(updated));
    }

    @DeleteMapping("/me/list/{animeId}/rewatch")
    public ResponseEntity<AnimeEntryResponse> cancelRewatch(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable UUID animeId
    ) {
        TrackedAnimeEntry updated = manageRewatchUseCase.cancelRewatch(currentUser.userId(), animeId);
        return ResponseEntity.ok(AnimeEntryResponse.from(updated));
    }

    @GetMapping("/users/{username}")
    public ResponseEntity<PublicUserProfileResponse> getPublicUserProfile(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable @Pattern(regexp = "^[a-zA-Z0-9]{3,20}$") String username
    ) {
        return ResponseEntity.ok(PublicUserProfileResponse.from(
                getPublicUserProfileUseCase.getPublicProfile(currentUser.userId(), username)
        ));
    }

    @GetMapping("/users/{username}/list")
    public ResponseEntity<AnimeEntryPageResponse> getUserAnimeList(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @PathVariable @Pattern(regexp = "^[a-zA-Z0-9]{3,20}$") String username,
            @RequestParam(required = false) WatchStatus status,
            @RequestParam(required = false) @Size(max = 64) String genre,
            @RequestParam(required = false) @Size(min = 1, max = 100) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        return ResponseEntity.ok(AnimeEntryPageResponse.from(
                getUserAnimeListUseCase.getUserList(currentUser.userId(), username, status, genre, q, page, size)
        ));
    }
}
