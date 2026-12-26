package com.amane.domain.model;

import com.amane.domain.exception.DomainRuleViolationException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Pure domain aggregate representing an Amane user account.
 * Enforces onboarding (RN-016), privacy defaults (RN-024..025),
 * logical deletion with 30-day grace period (RN-020..021), and GDPR anonymization (RN-022).
 */
public class User {

    public static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9]{3,20}$");
    public static final int MAX_BIO_LENGTH = 250;
    public static final int DELETION_GRACE_DAYS = 30;

    private final UUID id;
    private String username;
    private String email;
    private AccountStatus accountStatus;
    private String bio;
    private Visibility listVisibility;
    private Visibility notesVisibility;
    private final Instant createdAt;
    private Instant lastLoginAt;
    private Instant scheduledDeletionAt;

    public User(
            UUID id,
            String username,
            String email,
            AccountStatus accountStatus,
            String bio,
            Visibility listVisibility,
            Visibility notesVisibility,
            Instant createdAt,
            Instant lastLoginAt,
            Instant scheduledDeletionAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.username = username;
        this.email = email;
        this.accountStatus = Objects.requireNonNull(accountStatus, "accountStatus must not be null");
        this.bio = bio;
        this.listVisibility = Objects.requireNonNull(listVisibility, "listVisibility must not be null");
        this.notesVisibility = Objects.requireNonNull(notesVisibility, "notesVisibility must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.lastLoginAt = lastLoginAt;
        this.scheduledDeletionAt = scheduledDeletionAt;
    }

    /**
     * Provisions a new user authenticated via external OIDC provider (F-AUTH-001, RN-016, RN-024..025).
     */
    public static User createPendingOnboarding(UUID id, String email, Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        return new User(
                id,
                null,
                email,
                AccountStatus.PENDING_ONBOARDING,
                null,
                Visibility.PUBLIC,
                Visibility.PRIVATE,
                now,
                now,
                null
        );
    }

    /**
     * Records a successful login timestamp (F-AUTH-001).
     */
    public void recordLogin(Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        this.lastLoginAt = now;
    }

    /**
     * Completes onboarding by assigning a valid unique username and activating the account (F-AUTH-002, RN-016).
     */
    public void completeOnboarding(String chosenUsername) {
        if (this.accountStatus != AccountStatus.PENDING_ONBOARDING) {
            throw new DomainRuleViolationException(
                    "ONBOARDING_ALREADY_COMPLETED",
                    "Account is not in PENDING_ONBOARDING state."
            );
        }
        if (chosenUsername == null || !USERNAME_PATTERN.matcher(chosenUsername).matches()) {
            throw new DomainRuleViolationException(
                    "INVALID_USERNAME_FORMAT",
                    "Username must be 3 to 20 alphanumeric characters."
            );
        }
        this.username = chosenUsername;
        this.accountStatus = AccountStatus.ACTIVE;
    }

    /**
     * Updates profile bio and visibility settings (F-TRK-006, RN-024..025).
     */
    public void updateProfile(
            boolean updateBio,
            String newBio,
            Visibility newListVisibility,
            Visibility newNotesVisibility
    ) {
        if (this.accountStatus != AccountStatus.ACTIVE) {
            throw new DomainRuleViolationException(
                    "ACCOUNT_NOT_ACTIVE",
                    "Only active accounts can update profile settings."
            );
        }
        if (updateBio) {
            if (newBio != null && newBio.length() > MAX_BIO_LENGTH) {
                throw new DomainRuleViolationException(
                        "BIO_TOO_LONG",
                        "Bio must not exceed " + MAX_BIO_LENGTH + " characters."
                );
            }
            this.bio = newBio;
        }
        if (newListVisibility != null) {
            this.listVisibility = newListVisibility;
        }
        if (newNotesVisibility != null) {
            this.notesVisibility = newNotesVisibility;
        }
    }

    /**
     * Requests logical account deletion with a 30-day grace period (F-AUTH-004, RN-020).
     */
    public void requestDeletion(String confirmUsername, Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        if (this.accountStatus != AccountStatus.ACTIVE) {
            throw new DomainRuleViolationException(
                    "ACCOUNT_NOT_ACTIVE",
                    "Only active accounts can request deletion."
            );
        }
        if (this.username == null || !this.username.equals(confirmUsername)) {
            throw new DomainRuleViolationException(
                    "USERNAME_CONFIRMATION_MISMATCH",
                    "Confirmation username does not match the current account username."
            );
        }
        this.accountStatus = AccountStatus.PENDING_DELETION;
        this.scheduledDeletionAt = now.plus(DELETION_GRACE_DAYS, ChronoUnit.DAYS);
    }

    /**
     * Cancels logical deletion and restores the account during the 30-day grace period (F-AUTH-005, RN-021).
     */
    public void reactivate(Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        if (this.accountStatus != AccountStatus.PENDING_DELETION) {
            throw new DomainRuleViolationException(
                    "ACCOUNT_NOT_PENDING_DELETION",
                    "Only accounts in PENDING_DELETION state can be reactivated."
            );
        }
        if (this.scheduledDeletionAt == null || now.isAfter(this.scheduledDeletionAt)) {
            throw new DomainRuleViolationException(
                    "DELETION_GRACE_PERIOD_EXPIRED",
                    "The 30-day grace period for account reactivation has expired."
            );
        }
        this.accountStatus = AccountStatus.ACTIVE;
        this.scheduledDeletionAt = null;
        this.lastLoginAt = now;
    }

    /**
     * Permanently anonymizes personal fields after the 30-day grace period (RN-022).
     * Generates a non-reusable anonymous username fitting VARCHAR(20).
     */
    public void anonymizeForGdpr() {
        if (this.accountStatus != AccountStatus.PENDING_DELETION) {
            throw new DomainRuleViolationException(
                    "ACCOUNT_NOT_PENDING_DELETION",
                    "Only accounts in PENDING_DELETION state can be purged."
            );
        }
        String suffix = this.id.toString().replace("-", "").substring(0, 12);
        this.username = "deleted_" + suffix;
        this.email = null;
        this.bio = null;
        this.scheduledDeletionAt = null;
        this.accountStatus = AccountStatus.DELETED;
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public AccountStatus getAccountStatus() {
        return accountStatus;
    }

    public String getBio() {
        return bio;
    }

    public Visibility getListVisibility() {
        return listVisibility;
    }

    public Visibility getNotesVisibility() {
        return notesVisibility;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public Instant getScheduledDeletionAt() {
        return scheduledDeletionAt;
    }
}
