package com.amane.application.service;

import com.amane.domain.exception.AccessDeniedDomainException;
import com.amane.domain.exception.ConflictException;
import com.amane.domain.exception.ResourceNotFoundException;
import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.NotificationPreferences;
import com.amane.domain.model.User;
import com.amane.domain.model.UserDataExport;
import com.amane.domain.model.UserDataExport.ExportedAnimeEntry;
import com.amane.domain.model.UserDataExport.ExportedEpisodeRating;
import com.amane.domain.model.UserIdentity;
import com.amane.domain.port.in.auth.AuthenticateUserUseCase;
import com.amane.domain.port.in.auth.CompleteOnboardingUseCase;
import com.amane.domain.port.in.auth.ExportUserDataUseCase;
import com.amane.domain.port.in.auth.ManageAccountDeletionUseCase;
import com.amane.domain.port.in.auth.UpdatePrivacySettingsUseCase;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.IdGeneratorPort;
import com.amane.domain.port.out.NotificationPreferencesRepositoryPort;
import com.amane.domain.port.out.UserExportDataPort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service orchestrating OIDC provisioning, onboarding, privacy settings,
 * account deletion/reactivation, and GDPR data export (F-AUTH-001..006, F-TRK-006).
 */
@Service
public class AuthService implements
        AuthenticateUserUseCase,
        CompleteOnboardingUseCase,
        UpdatePrivacySettingsUseCase,
        ManageAccountDeletionUseCase,
        ExportUserDataUseCase {

    private final UserRepositoryPort userRepositoryPort;
    private final NotificationPreferencesRepositoryPort notificationPreferencesRepositoryPort;
    private final UserExportDataPort userExportDataPort;
    private final IdGeneratorPort idGeneratorPort;
    private final ClockPort clockPort;

    public AuthService(
            UserRepositoryPort userRepositoryPort,
            NotificationPreferencesRepositoryPort notificationPreferencesRepositoryPort,
            UserExportDataPort userExportDataPort,
            IdGeneratorPort idGeneratorPort,
            ClockPort clockPort
    ) {
        this.userRepositoryPort = userRepositoryPort;
        this.notificationPreferencesRepositoryPort = notificationPreferencesRepositoryPort;
        this.userExportDataPort = userExportDataPort;
        this.idGeneratorPort = idGeneratorPort;
        this.clockPort = clockPort;
    }

    @Override
    @Transactional
    public User authenticateOrProvision(String authProvider, String externalId, String email) {
        Instant now = clockPort.nowUtc();
        return userRepositoryPort.findByIdentity(authProvider, externalId)
                .map(existing -> handleExistingUserLogin(existing, now))
                .orElseGet(() -> provisionNewUser(authProvider, externalId, email, now));
    }

    @Override
    @Transactional(readOnly = true)
    public User getUserById(UUID userId) {
        return loadUserOrThrow(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<User> findUserByIdentity(String authProvider, String externalId) {
        return userRepositoryPort.findByIdentity(authProvider, externalId);
    }

    @Override
    @Transactional
    public User completeOnboarding(UUID userId, CompleteOnboardingCommand command) {
        User user = loadUserOrThrow(userId);
        user.completeOnboarding(command.username());

        if (userRepositoryPort.existsByUsernameIgnoreCase(command.username())) {
            throw new ConflictException(
                    "USERNAME_ALREADY_TAKEN",
                    "The username '" + command.username() + "' is already in use."
            );
        }

        User saved = userRepositoryPort.save(user);

        // RN-018: strict opt-in (defaults to false when null or omitted)
        Instant now = clockPort.nowUtc();
        NotificationPreferences preferences = new NotificationPreferences(
                saved.getId(),
                Boolean.TRUE.equals(command.emailRecommendations()),
                Boolean.TRUE.equals(command.emailFriendRequests()),
                Boolean.TRUE.equals(command.emailSequels()),
                now
        );
        notificationPreferencesRepositoryPort.save(preferences);
        return saved;
    }

    @Override
    @Transactional
    public User updateProfileAndPrivacy(UUID userId, UpdateProfileCommand command) {
        User user = loadUserOrThrow(userId);
        user.updateProfile(
                command.updateBio(),
                command.bio(),
                command.listVisibility(),
                command.notesVisibility()
        );
        return userRepositoryPort.save(user);
    }

    @Override
    @Transactional
    public User requestDeletion(UUID userId, String confirmUsername) {
        User user = loadUserOrThrow(userId);
        user.requestDeletion(confirmUsername, clockPort.nowUtc());
        return userRepositoryPort.save(user);
    }

    @Override
    @Transactional
    public User reactivateAccount(UUID userId) {
        User user = loadUserOrThrow(userId);
        user.reactivate(clockPort.nowUtc());
        return userRepositoryPort.save(user);
    }

    @Override
    @Transactional(readOnly = true)
    public UserDataExport exportUserData(UUID userId) {
        User user = loadUserOrThrow(userId);
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new AccessDeniedDomainException(
                    "ACCOUNT_NOT_ACTIVE",
                    "Only active accounts can export personal data."
            );
        }
        Instant now = clockPort.nowUtc();
        NotificationPreferences preferences = notificationPreferencesRepositoryPort.findByUserId(userId)
                .orElseGet(() -> NotificationPreferences.defaultOptOut(userId, now));
        List<ExportedAnimeEntry> entries = userExportDataPort.findExportEntriesByUserId(userId);
        List<UserDataExport.ExportedFavoriteAnimeItem> favorites =
                userExportDataPort.findExportFavoritesByUserId(userId);
        List<ExportedEpisodeRating> episodeRatings =
                userExportDataPort.findExportEpisodeRatingsByUserId(userId);
        return new UserDataExport(now, user, preferences, entries, favorites, episodeRatings);
    }

    private User handleExistingUserLogin(User existing, Instant now) {
        if (existing.getAccountStatus() == AccountStatus.DELETED) {
            throw new AccessDeniedDomainException(
                    "ACCOUNT_DELETED",
                    "This account has been permanently deleted."
            );
        }
        if (existing.getAccountStatus() == AccountStatus.ACTIVE) {
            existing.recordLogin(now);
            return userRepositoryPort.save(existing);
        }
        return existing;
    }

    private User provisionNewUser(String authProvider, String externalId, String email, Instant now) {
        UUID userId = idGeneratorPort.nextId();
        User newUser = User.createPendingOnboarding(userId, email, now);
        User saved = userRepositoryPort.save(newUser);

        UserIdentity identity = new UserIdentity(
                idGeneratorPort.nextId(),
                userId,
                authProvider,
                externalId,
                now
        );
        userRepositoryPort.saveIdentity(identity);
        notificationPreferencesRepositoryPort.save(NotificationPreferences.defaultOptOut(userId, now));
        return saved;
    }

    private User loadUserOrThrow(UUID userId) {
        return userRepositoryPort.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "USER_NOT_FOUND",
                        "User not found: " + userId
                ));
    }
}
