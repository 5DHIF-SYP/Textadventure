package at.htl.textadventure.persistence;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.application.session.InvalidPlayerSessionException;
import at.htl.textadventure.application.session.IssuedPlayerSession;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.application.session.PlayerSessionStore;
import at.htl.textadventure.application.session.SchoolDirectory;
import at.htl.textadventure.application.session.SessionLoginException;
import at.htl.textadventure.application.session.StoredPlayerSession;
import at.htl.textadventure.domain.player.PlayerIdentity;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class JdbcPlayerSessionStoreTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    private static final Instant CREATED = Instant.parse("2026-01-01T12:00:00Z");
    private static final Instant EXPIRES = Instant.parse("2026-01-31T12:00:00Z");
    private static final SchoolDirectory SCHOOL = (username, password) -> "a".repeat(64);

    @Test
    @DisplayName("E10-05 / NFR-07: stores a stable identity and only its supplied token digest")
    void storesIdentityAndSessionMetadata() {
        var player = new PlayerIdentity(UUID.randomUUID(), "Ada");
        var hash = "1".repeat(64);
        try (var context = startApplication()) {
            var store = context.getBean(PlayerSessionStore.class);
            var jdbc = context.getBean(JdbcTemplate.class);
            store.create(player, hash, CREATED, EXPIRES);

            assertThat(store.findByTokenHash(hash)).contains(new StoredPlayerSession(player, EXPIRES));
            assertThat(store.findByTokenHash("0".repeat(64))).isEmpty();
            assertThat(jdbc.queryForObject("SELECT token_hash FROM player_session WHERE player_id = ?",
                    String.class, player.id())).isEqualTo(hash);
            assertThat(jdbc.queryForObject("SELECT created_at FROM player_session WHERE player_id = ?",
                    Timestamp.class, player.id()).toInstant()).isEqualTo(CREATED);
        }
    }

    @Test
    @DisplayName("E10-05: school and guest names share one case-insensitive, normalized namespace")
    void preventsDuplicateNamesAndReleasesGuestReservations() {
        try (var context = startApplication()) {
            var service = context.getBean(PlayerSessionService.class);
            var first = service.create("Café");
            assertThatThrownBy(() -> service.signIn(SCHOOL, "student", "password", "CAFE\u0301"))
                    .isInstanceOfSatisfying(SessionLoginException.class, error ->
                            assertThat(error.reason()).isEqualTo(SessionLoginException.Reason.PLAYER_NAME_TAKEN));
            service.revoke(first.token());
            var school = service.signIn(SCHOOL, "student", "password", "Café");
            assertThat(school.player().id()).isNotEqualTo(first.player().id());
            assertThatThrownBy(() -> service.create("café")).isInstanceOf(SessionLoginException.class);
            assertThatThrownBy(() -> service.authenticate(first.token())).isInstanceOf(InvalidPlayerSessionException.class);
        }
    }

    @Test
    void racingNameClaimsCreateExactlyOneGuest() throws Exception {
        try (var context = startApplication(); var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var service = context.getBean(PlayerSessionService.class);
            var gate = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Callable<Boolean> join = () -> {
                gate.await();
                try {
                    service.create("Shared nickname");
                    return true;
                } catch (SessionLoginException error) {
                    assertThat(error.reason()).isEqualTo(SessionLoginException.Reason.PLAYER_NAME_TAKEN);
                    return false;
                }
            };
            var first = pool.submit(join);
            var second = pool.submit(join);
            gate.countDown();
            assertThat(java.util.List.of(first.get(10, java.util.concurrent.TimeUnit.SECONDS),
                    second.get(10, java.util.concurrent.TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @DisplayName("E11-04: failed session creation rolls back its newly inserted identity")
    void rollsBackPlayerWhenTokenHashCollides() {
        var original = new PlayerIdentity(UUID.randomUUID(), "Original");
        var rejected = new PlayerIdentity(UUID.randomUUID(), "Rejected");
        var hash = "4".repeat(64);
        try (var context = startApplication()) {
            var store = context.getBean(PlayerSessionStore.class);
            var jdbc = context.getBean(JdbcTemplate.class);
            store.create(original, hash, CREATED, EXPIRES);

            assertThatThrownBy(() -> store.create(rejected, hash, CREATED, EXPIRES))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_identity WHERE id = ?",
                    Integer.class, rejected.id())).isZero();
            assertThat(store.findByTokenHash(hash)).contains(new StoredPlayerSession(original, EXPIRES));
        }
    }

    @Test
    @DisplayName("E10-05 / NFR-05: database rejects malformed hashes, invalid expiry and orphan sessions")
    void enforcesPersistenceConstraints() {
        try (var context = startApplication()) {
            var store = context.getBean(PlayerSessionStore.class);
            var jdbc = context.getBean(JdbcTemplate.class);
            var badHashPlayer = new PlayerIdentity(UUID.randomUUID(), "Bad hash");
            var badExpiryPlayer = new PlayerIdentity(UUID.randomUUID(), "Bad expiry");
            var badNamePlayer = new PlayerIdentity(UUID.randomUUID(), " ");

            assertThatThrownBy(() -> store.create(badHashPlayer, "not-a-digest", CREATED, EXPIRES))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> store.create(badExpiryPlayer, "5".repeat(64), CREATED, CREATED))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> store.create(badNamePlayer, "6".repeat(64), CREATED, EXPIRES))
                    .isInstanceOf(DataIntegrityViolationException.class);
            for (var player : new PlayerIdentity[]{badHashPlayer, badExpiryPlayer, badNamePlayer}) {
                assertThat(jdbc.queryForObject("SELECT count(*) FROM player_identity WHERE id = ?",
                        Integer.class, player.id())).isZero();
            }
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO player_session (token_hash, player_id, created_at, expires_at)
                    VALUES (?, ?, ?, ?)
                    """, "7".repeat(64), UUID.randomUUID(), Timestamp.from(CREATED), Timestamp.from(EXPIRES)))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Test
    @DisplayName("E10-07 / E11-05 (identity): restart preserves identity and absolute expiry; revocation also survives")
    void resumesIdentityAcrossRestartAndPreservesRevocation() {
        IssuedPlayerSession issued;
        try (var context = startApplication()) {
            issued = context.getBean(PlayerSessionService.class).signIn(
                    (username, password) -> "b".repeat(64), "student", "test", "Returning player");
            assertThat(issued.expiresAt()).isEqualTo(EXPIRES);
            var jdbc = context.getBean(JdbcTemplate.class);
            var storedHash = jdbc.queryForObject("SELECT token_hash FROM player_session WHERE player_id = ?",
                    String.class, issued.player().id());
            assertThat(storedHash).matches("[0-9a-f]{64}").isNotEqualTo(issued.token());
        }

        try (var context = startApplication(Clock.fixed(EXPIRES.minusSeconds(1), ZoneOffset.UTC))) {
            var service = context.getBean(PlayerSessionService.class);
            // Startup never renews the expiry or replaces the player's UUID.
            assertThat(service.authenticate(issued.token()))
                    .isEqualTo(new StoredPlayerSession(issued.player(), EXPIRES));
            assertThat(context.getBean(Flyway.class).info().applied()).hasSize(9);
            assertThat(context.getBean(Flyway.class).info().pending()).isEmpty();
            service.revoke(issued.token());
        }

        try (var context = startApplication()) {
            assertThatThrownBy(() -> context.getBean(PlayerSessionService.class).authenticate(issued.token()))
                    .isInstanceOf(InvalidPlayerSessionException.class);
            var jdbc = context.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("SELECT player_name FROM player_identity WHERE id = ?",
                    String.class, issued.player().id())).isEqualTo(issued.player().playerName());
            var signedIn = context.getBean(PlayerSessionService.class).signIn(
                    (username, password) -> "b".repeat(64), "changed-school-name", "test", null);
            assertThat(signedIn.player()).isEqualTo(issued.player());
            assertThat(signedIn.token()).isNotEqualTo(issued.token());
        }
    }

    @Test
    @DisplayName("E10-07 / NFR-05: an expired credential remains invalid after application restart")
    void expiredSessionDoesNotResumeAfterRestart() {
        IssuedPlayerSession issued;
        try (var context = startApplication()) {
            issued = context.getBean(PlayerSessionService.class).create("Expired player");
        }
        try (var context = startApplication(Clock.fixed(issued.expiresAt(), ZoneOffset.UTC))) {
            assertThatThrownBy(() -> context.getBean(PlayerSessionService.class).authenticate(issued.token()))
                    .isInstanceOf(InvalidPlayerSessionException.class);
            var jdbc = context.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("SELECT expires_at FROM player_session WHERE player_id = ?",
                    Timestamp.class, issued.player().id()).toInstant()).isEqualTo(issued.expiresAt());
            var replacement = context.getBean(PlayerSessionService.class).create("Expired player");
            assertThat(replacement.player().id()).isNotEqualTo(issued.player().id());
        }
    }

    private ConfigurableApplicationContext startApplication() {
        return startApplication(Clock.fixed(CREATED, ZoneOffset.UTC));
    }

    private ConfigurableApplicationContext startApplication(Clock clock) {
        var properties = Map.of(
                "spring.datasource.url", POSTGRES.getJdbcUrl(),
                "spring.datasource.username", POSTGRES.getUsername(),
                "spring.datasource.password", POSTGRES.getPassword(),
                "spring.datasource.hikari.connection-timeout", "2000",
                "spring.datasource.hikari.initialization-fail-timeout", "1000",
                "spring.main.banner-mode", "off");
        var arguments = properties.entrySet().stream()
                .map(entry -> "--" + entry.getKey() + "=" + entry.getValue())
                .toArray(String[]::new);
        return new SpringApplicationBuilder(TextadventureApplication.class)
                .web(WebApplicationType.NONE)
                .initializers(context -> context.getBeanFactory().registerSingleton("sessionTestClock", clock))
                .run(arguments);
    }
}
