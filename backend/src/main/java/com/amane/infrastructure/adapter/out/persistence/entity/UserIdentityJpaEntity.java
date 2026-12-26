package com.amane.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_identities")
public class UserIdentityJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "auth_provider", nullable = false, length = 32, updatable = false)
    private String authProvider;

    @Column(name = "external_id", nullable = false, length = 255, updatable = false)
    private String externalId;

    @Column(name = "linked_at", nullable = false, updatable = false)
    private Instant linkedAt;

    protected UserIdentityJpaEntity() {
    }

    public UserIdentityJpaEntity(UUID id, UUID userId, String authProvider, String externalId, Instant linkedAt) {
        this.id = id;
        this.userId = userId;
        this.authProvider = authProvider;
        this.externalId = externalId;
        this.linkedAt = linkedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getAuthProvider() {
        return authProvider;
    }

    public String getExternalId() {
        return externalId;
    }

    public Instant getLinkedAt() {
        return linkedAt;
    }
}
