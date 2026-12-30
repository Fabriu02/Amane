package com.amane.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Verifies Flyway V001__initial_schema.sql and critical 3FN / RN-xxx DB constraints on real PostgreSQL 16 (T-006).
 * Automatically skipped when Docker is not available locally; runs in full on CI or Docker-enabled environments.
 */
@Testcontainers(disabledWithoutDocker = true)
class InitialSchemaMigrationIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @BeforeAll
    static void migrateSchema() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @Test
    void enforcesCaseInsensitiveUsernameUniquenessAndPgTrgmExtension() throws Exception {
        try (Connection conn = openConnection()) {
            try (ResultSet rs = conn.createStatement()
                    .executeQuery("SELECT extname FROM pg_extension WHERE extname = 'pg_trgm'")) {
                assertThat(rs.next()).isTrue();
            }

            insertUser(conn, UUID.randomUUID(), "Sakura01");
            assertThatThrownBy(() -> insertUser(conn, UUID.randomUUID(), "sakura01"))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void enforcesSymmetricActiveFriendshipPairAndPendingRecommendationUniqueness() throws Exception {
        try (Connection conn = openConnection()) {
            UUID alice = UUID.randomUUID();
            UUID bob = UUID.randomUUID();
            UUID anime = UUID.randomUUID();
            insertUser(conn, alice, "Alice01");
            insertUser(conn, bob, "Bob01");
            insertAnime(conn, anime);

            // A -> B PENDING
            insertFriendship(conn, alice, bob, "PENDING");
            // Reverse B -> A PENDING must violate uq_friendships_active_pair
            assertThatThrownBy(() -> insertFriendship(conn, bob, alice, "PENDING"))
                    .isInstanceOf(SQLException.class);

            // Duplicate PENDING recommendation for same recipient + anime must fail (RN-008)
            insertRecommendation(conn, alice, bob, anime, "PENDING");
            assertThatThrownBy(() -> insertRecommendation(conn, alice, bob, anime, "PENDING"))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void createsDiscordLinkTokensTableWithUniqueTokenHashAndUserCascade() throws Exception {
        try (Connection conn = openConnection()) {
            UUID userId = UUID.randomUUID();
            insertUser(conn, userId, "Link01");
            String hash = "a".repeat(64);
            insertDiscordLinkToken(conn, userId, hash);

            assertThatThrownBy(() -> insertDiscordLinkToken(conn, userId, hash))
                    .isInstanceOf(SQLException.class);

            conn.createStatement().executeUpdate("DELETE FROM users WHERE id = '" + userId + "'");
            try (ResultSet rs = conn.createStatement()
                    .executeQuery("SELECT COUNT(*) FROM discord_link_tokens WHERE user_id = '" + userId + "'")) {
                rs.next();
                assertThat(rs.getInt(1)).isZero();
            }
        }
    }

    private void insertDiscordLinkToken(Connection conn, UUID userId, String tokenHash) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO discord_link_tokens (id, user_id, token_hash, expires_at, created_at) "
                        + "VALUES (?, ?, ?, NOW() + INTERVAL '10 minutes', NOW())")) {
            ps.setObject(1, UUID.randomUUID());
            ps.setObject(2, userId);
            ps.setString(3, tokenHash);
            ps.executeUpdate();
        }
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private void insertUser(Connection conn, UUID id, String username) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO users (id, username, account_status, created_at) VALUES (?, ?, 'ACTIVE', NOW())")) {
            ps.setObject(1, id);
            ps.setString(2, username);
            ps.executeUpdate();
        }
    }

    private void insertAnime(Connection conn, UUID id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO animes (id, canonical_title, format, airing_status, last_synced_at) VALUES (?, 'Frieren', 'TV', 'FINISHED', NOW())")) {
            ps.setObject(1, id);
            ps.executeUpdate();
        }
    }

    private void insertFriendship(Connection conn, UUID requester, UUID addressee, String status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO friendships (id, requester_id, addressee_id, status, created_at) VALUES (?, ?, ?, ?, NOW())")) {
            ps.setObject(1, UUID.randomUUID());
            ps.setObject(2, requester);
            ps.setObject(3, addressee);
            ps.setString(4, status);
            ps.executeUpdate();
        }
    }

    private void insertRecommendation(Connection conn, UUID sender, UUID recipient, UUID anime, String status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO recommendations (id, sender_id, recipient_id, anime_id, reason, status, sent_at) VALUES (?, ?, ?, ?, 'Amazing animation and story!', ?, NOW())")) {
            ps.setObject(1, UUID.randomUUID());
            ps.setObject(2, sender);
            ps.setObject(3, recipient);
            ps.setObject(4, anime);
            ps.setString(5, status);
            ps.executeUpdate();
        }
    }
}
