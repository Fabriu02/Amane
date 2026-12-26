package com.amane.infrastructure.adapter.out.persistence.entity;

import com.amane.domain.model.AccountStatus;
import com.amane.domain.model.Visibility;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class UserJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "username", length = 20)
    private String username;

    @Column(name = "email", length = 255)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 24)
    private AccountStatus accountStatus;

    @Column(name = "bio", length = 250)
    private String bio;

    @Enumerated(EnumType.STRING)
    @Column(name = "list_visibility", nullable = false, length = 16)
    private Visibility listVisibility;

    @Enumerated(EnumType.STRING)
    @Column(name = "notes_visibility", nullable = false, length = 16)
    private Visibility notesVisibility;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "scheduled_deletion_at")
    private Instant scheduledDeletionAt;

    protected UserJpaEntity() {
    }

    public UserJpaEntity(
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
        this.id = id;
        this.username = username;
        this.email = email;
        this.accountStatus = accountStatus;
        this.bio = bio;
        this.listVisibility = listVisibility;
        this.notesVisibility = notesVisibility;
        this.createdAt = createdAt;
        this.lastLoginAt = lastLoginAt;
        this.scheduledDeletionAt = scheduledDeletionAt;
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
