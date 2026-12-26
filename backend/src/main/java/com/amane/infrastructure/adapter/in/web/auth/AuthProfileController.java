package com.amane.infrastructure.adapter.in.web.auth;

import com.amane.domain.model.User;
import com.amane.domain.model.UserDataExport;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.domain.port.in.auth.CompleteOnboardingUseCase;
import com.amane.domain.port.in.auth.CompleteOnboardingUseCase.CompleteOnboardingCommand;
import com.amane.domain.port.in.auth.ExportUserDataUseCase;
import com.amane.domain.port.in.auth.ManageAccountDeletionUseCase;
import com.amane.domain.port.in.auth.UpdatePrivacySettingsUseCase;
import com.amane.domain.port.in.auth.UpdatePrivacySettingsUseCase.UpdateProfileCommand;
import com.amane.infrastructure.adapter.in.web.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter for Auth & Profile endpoints defined in openapi.yaml (/api/v1/me/**, /api/v1/auth/logout).
 */
@RestController
@RequestMapping("/api/v1")
public class AuthProfileController {

    private final AuthenticateUserUseCase authenticateUserUseCase;
    private final CompleteOnboardingUseCase completeOnboardingUseCase;
    private final UpdatePrivacySettingsUseCase updatePrivacySettingsUseCase;
    private final ManageAccountDeletionUseCase manageAccountDeletionUseCase;
    private final ExportUserDataUseCase exportUserDataUseCase;

    public AuthProfileController(
            AuthenticateUserUseCase authenticateUserUseCase,
            CompleteOnboardingUseCase completeOnboardingUseCase,
            UpdatePrivacySettingsUseCase updatePrivacySettingsUseCase,
            ManageAccountDeletionUseCase manageAccountDeletionUseCase,
            ExportUserDataUseCase exportUserDataUseCase
    ) {
        this.authenticateUserUseCase = authenticateUserUseCase;
        this.completeOnboardingUseCase = completeOnboardingUseCase;
        this.updatePrivacySettingsUseCase = updatePrivacySettingsUseCase;
        this.manageAccountDeletionUseCase = manageAccountDeletionUseCase;
        this.exportUserDataUseCase = exportUserDataUseCase;
    }

    @GetMapping("/me")
    public ResponseEntity<CurrentUserProfileResponse> getCurrentUser(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser
    ) {
        User user = authenticateUserUseCase.getUserById(currentUser.userId());
        return ResponseEntity.ok(CurrentUserProfileResponse.from(user));
    }

    @PatchMapping("/me")
    public ResponseEntity<CurrentUserProfileResponse> updateProfileAndPrivacy(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        User updated = updatePrivacySettingsUseCase.updateProfileAndPrivacy(
                currentUser.userId(),
                new UpdateProfileCommand(
                        request.isBioProvided(),
                        request.getBio(),
                        request.getListVisibility(),
                        request.getNotesVisibility()
                )
        );
        return ResponseEntity.ok(CurrentUserProfileResponse.from(updated));
    }

    @PostMapping("/me/onboarding")
    public ResponseEntity<CurrentUserProfileResponse> completeOnboarding(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @Valid @RequestBody CompleteOnboardingRequest request
    ) {
        CompleteOnboardingRequest.NotificationPreferencesPayload prefs = request.emailPreferences();
        CompleteOnboardingCommand command = new CompleteOnboardingCommand(
                request.username(),
                prefs != null && prefs.emailRecommendations(),
                prefs != null && prefs.emailFriendRequests(),
                prefs != null && prefs.emailSequels()
        );
        User activated = completeOnboardingUseCase.completeOnboarding(currentUser.userId(), command);
        return ResponseEntity.ok(CurrentUserProfileResponse.from(activated));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser
    ) {
        // Stateless Bearer JWT API (ADR-007): client discards local tokens; endpoint acknowledges logout (F-AUTH-003).
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/me/deletion-request")
    public ResponseEntity<AccountDeletionResponse> requestAccountDeletion(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser,
            @Valid @RequestBody AccountDeletionRequest request
    ) {
        User pendingDeletion = manageAccountDeletionUseCase.requestDeletion(
                currentUser.userId(),
                request.confirmUsername()
        );
        return ResponseEntity.ok(AccountDeletionResponse.from(pendingDeletion));
    }

    @PostMapping("/me/reactivate")
    public ResponseEntity<CurrentUserProfileResponse> reactivateAccount(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser
    ) {
        User reactivated = manageAccountDeletionUseCase.reactivateAccount(currentUser.userId());
        return ResponseEntity.ok(CurrentUserProfileResponse.from(reactivated));
    }

    @GetMapping("/me/export")
    public ResponseEntity<UserDataExportResponse> exportUserData(
            @RequestAttribute(AuthenticatedUser.REQUEST_ATTRIBUTE) AuthenticatedUser currentUser
    ) {
        UserDataExport export = exportUserDataUseCase.exportUserData(currentUser.userId());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"amane-export.json\"")
                .body(UserDataExportResponse.from(export));
    }
}
