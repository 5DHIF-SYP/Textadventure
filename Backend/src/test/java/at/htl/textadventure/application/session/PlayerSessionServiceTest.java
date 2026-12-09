package at.htl.textadventure.application.session;

import at.htl.textadventure.config.PlayerSessionProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PlayerSessionServiceTest {
    private final PlayerSessionStore store = mock(PlayerSessionStore.class);
    private final Clock clock = mock(Clock.class);
    private final Instant now = Instant.parse("2026-11-25T12:00:00Z");
    private final Map<String, StoredPlayerSession> persisted = new HashMap<>();
    private PlayerSessionService sessions;

    @Test
    @DisplayName("NFR-12/NFR-07: session lifecycle logs identify players without names, tokens or hashes")
    void logsLifecycleWithoutCredentials() {
        try (var logs = new at.htl.textadventure.logging.RecordedLogs()) {
            var issued = sessions.create("PRIVATE_NAME");
            String hash = persisted.keySet().iterator().next();
            sessions.authenticate(issued.token());
            sessions.revoke(issued.token());
            assertThat(logs.text()).contains("session.created playerId=" + issued.player().id(),
                    "session.authenticated", "session.revoked").doesNotContain("PRIVATE_NAME", issued.token(), hash);
        }
    }

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(now);
        sessions = new PlayerSessionService(store, clock, new PlayerSessionProperties(Duration.ofDays(30)));
        doAnswer(call -> {
            String hash = call.getArgument(1);
            assertThat(hash).matches("[0-9a-f]{64}");
            persisted.put(hash, new StoredPlayerSession(call.getArgument(0), call.getArgument(3)));
            return null;
        }).when(store).create(any(), anyString(), any(), any());
        when(store.findByTokenHash(anyString())).thenAnswer(call ->
                java.util.Optional.ofNullable(persisted.get(call.getArgument(0))));
        doAnswer(call -> persisted.remove(call.getArgument(0))).when(store).revoke(anyString());
    }

    @Test
    @DisplayName("E10-05 / NFR-07: creates random identity and secret, stores only hash and minimal metadata")
    void createsIdentityWithHashedSecret() {
        var created = sessions.create("  Explorer  ");
        assertThat(created.player().playerName()).isEqualTo("Explorer");
        assertThat(created.player().id()).isNotNull();
        assertThat(Base64.getUrlDecoder().decode(created.token())).hasSize(32);
        assertThat(created.expiresAt()).isEqualTo(now.plus(Duration.ofDays(30)));
        assertThat(persisted).hasSize(1).doesNotContainKey(created.token());
        assertThat(created.toString()).doesNotContain(created.token()).contains("REDACTED");
        assertThat(sessions.authenticate(created.token()).player()).isEqualTo(created.player());
    }

    @Test
    @DisplayName("E10-05 / NFR-05: duplicate player names create isolated identities and credentials")
    void sameNameNeverSelectsAnExistingIdentity() {
        var first = sessions.create("Explorer");
        var second = sessions.create("Explorer");
        assertThat(first.player().id()).isNotEqualTo(second.player().id());
        assertThat(first.token()).isNotEqualTo(second.token());
        assertThat(sessions.authenticate(first.token()).player()).isEqualTo(first.player());
        assertThat(sessions.authenticate(second.token()).player()).isEqualTo(second.player());
    }

    @Test
    @DisplayName("E10-07 / E11-05 (identity): reconnect and reconstructed service recover the existing player")
    void reconnectDoesNotCreateOrModifyPlayer() {
        var created = sessions.create("Explorer");
        for (int reconnect = 0; reconnect < 3; reconnect++) {
            sessions = new PlayerSessionService(store, clock, new PlayerSessionProperties(Duration.ofDays(1)));
            assertThat(sessions.authenticate(created.token()))
                    .isEqualTo(new StoredPlayerSession(created.player(), created.expiresAt()));
        }
        // Changing configuration affects only newly created sessions, not persisted expiry.
        assertThat(persisted).hasSize(1);
    }

    @Test
    @DisplayName("E10-07: expiration uses the injected clock, is absolute, and expires at equality")
    void expiryIsNotExtendedByActivity() {
        var created = sessions.create("Explorer");
        when(clock.instant()).thenReturn(created.expiresAt().minusNanos(1));
        assertThat(sessions.authenticate(created.token()).expiresAt()).isEqualTo(created.expiresAt());
        when(clock.instant()).thenReturn(created.expiresAt());
        assertThatThrownBy(() -> sessions.authenticate(created.token())).isInstanceOf(InvalidPlayerSessionException.class);
        when(clock.instant()).thenReturn(created.expiresAt().plusSeconds(1));
        assertThatThrownBy(() -> sessions.authenticate(created.token())).isInstanceOf(InvalidPlayerSessionException.class);
        assertThat(persisted).hasSize(1); // Expiry cannot delete a player's data.
    }

    @Test
    @DisplayName("NFR-05: revoking one session prevents reuse and leaves another player authorized")
    void revocationIsIsolated() {
        var first = sessions.create("Explorer");
        var second = sessions.create("Explorer");
        sessions.revoke(first.token());
        assertThatThrownBy(() -> sessions.authenticate(first.token())).isInstanceOf(InvalidPlayerSessionException.class);
        assertThat(sessions.authenticate(second.token()).player()).isEqualTo(second.player());
        assertThatThrownBy(() -> sessions.revoke(first.token())).isInstanceOf(InvalidPlayerSessionException.class);
    }

    @ParameterizedTest
    @MethodSource("invalidNames")
    @DisplayName("NFR-06 / NFR-07: reject missing, oversized, blank and control-character names before persistence")
    void invalidNameDoesNotCreatePlayer(String name) {
        assertThatThrownBy(() -> sessions.create(name)).isInstanceOf(InvalidPlayerNameException.class);
        verifyNoInteractions(store);
    }

    static Stream<String> invalidNames() {
        return Stream.of(null, "", "   ", "\u2003", "x".repeat(65), "hello\nworld", "\tExplorer", "hi\u0000", "hi\u007f");
    }

    @Test
    void nameBoundaryAndUnicodeAreAccepted() {
        assertThat(sessions.create("x".repeat(64)).player().playerName()).hasSize(64);
        assertThat(sessions.create("Caf\u00e9 \uD83D\uDDDD").player().playerName()).isEqualTo("Caf\u00e9 \uD83D\uDDDD");
    }

    @Test
    void expiryUsesPostgreSqlTimestampPrecision() {
        when(clock.instant()).thenReturn(Instant.parse("2026-11-25T12:00:00.123456789Z"));
        assertThat(sessions.create("Explorer").expiresAt())
                .isEqualTo(Instant.parse("2026-12-25T12:00:00.123456Z"));
    }

    @ParameterizedTest
    @MethodSource("invalidTokens")
    @DisplayName("NFR-05: malformed credentials never reach persistence or select a player")
    void rejectsMalformedTokens(String token) {
        assertThatThrownBy(() -> sessions.authenticate(token)).isInstanceOf(InvalidPlayerSessionException.class);
        verifyNoInteractions(store);
    }

    static Stream<String> invalidTokens() {
        return Stream.of(null, "", "Explorer", "A".repeat(42), "A".repeat(44), "A".repeat(42) + "B", "A".repeat(42) + "=", " ".repeat(43));
    }

    @Test
    void rejectsUnknownCanonicalToken() {
        assertThatThrownBy(() -> sessions.authenticate("A".repeat(43))).isInstanceOf(InvalidPlayerSessionException.class);
    }

    @Test
    void validatesLifetimeConfiguration() {
        assertThatThrownBy(() -> new PlayerSessionProperties(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PlayerSessionProperties(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PlayerSessionProperties(Duration.ofSeconds(-1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PlayerSessionProperties(Duration.ofDays(366))).isInstanceOf(IllegalArgumentException.class);
        assertThat(new PlayerSessionProperties(Duration.ofSeconds(1)).ttl()).isEqualTo(Duration.ofSeconds(1));
    }
}
