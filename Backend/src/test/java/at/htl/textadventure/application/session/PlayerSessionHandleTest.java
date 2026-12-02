package at.htl.textadventure.application.session;

import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.config.PlayerSessionProperties;
import at.htl.textadventure.domain.player.PlayerIdentity;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** E10-05/E13-08: authorized long-lived request revalidation, without raw-token retention. */
class PlayerSessionHandleTest {
    private final PlayerSessionStore store = mock(PlayerSessionStore.class);
    private final Clock clock = mock(Clock.class);
    private final Instant now = Instant.parse("2026-11-25T12:00:00Z");
    private final PlayerIdentity player = new PlayerIdentity(UUID.randomUUID(), "Explorer");
    private final StoredPlayerSession session = new StoredPlayerSession(player, now.plusSeconds(60));
    private final PlayerSessionService sessions = new PlayerSessionService(store, clock,
            new PlayerSessionProperties(Duration.ofDays(30)));

    private PlayerSessionHandle open() {
        when(clock.instant()).thenReturn(now);
        when(store.findByTokenHash(anyString())).thenReturn(Optional.of(session));
        return sessions.openHandle("A".repeat(43));
    }

    @Test void handleIsRedactedAndBoundToItsOriginalPlayer() {
        var handle = open();
        assertThat(handle.playerId()).isEqualTo(player.id());
        assertThat(handle.tokenHash()).matches("[0-9a-f]{64}").isNotEqualTo("A".repeat(43));
        assertThat(handle.toString()).doesNotContain(handle.tokenHash(), "A".repeat(43));
        assertThat(sessions.revalidate(handle)).isEqualTo(session);
    }
    @Test void revocationAndNullHandlesFailClosed() {
        var handle = open();
        when(store.findByTokenHash(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> sessions.revalidate(handle)).isInstanceOf(InvalidPlayerSessionException.class);
        assertThatThrownBy(() -> sessions.revalidate(null)).isInstanceOf(InvalidPlayerSessionException.class);
    }
    @Test void expiryAtEqualityInvalidatesAHandle() {
        var handle = open();
        when(clock.instant()).thenReturn(session.expiresAt());
        assertThatThrownBy(() -> sessions.revalidate(handle)).isInstanceOf(InvalidPlayerSessionException.class);
    }
    @Test void changedIdentityBindingFailsClosed() {
        var handle = open();
        when(store.findByTokenHash(anyString())).thenReturn(Optional.of(new StoredPlayerSession(
                new PlayerIdentity(UUID.randomUUID(), "Explorer"), session.expiresAt())));
        assertThatThrownBy(() -> sessions.revalidate(handle)).isInstanceOf(InvalidPlayerSessionException.class);
    }
    @Test void resolverKeepsTheStrictSingleBearerHeaderContract() {
        open();
        var resolver = new CurrentPlayerResolver(sessions);
        var request = new MockHttpServletRequest();
        request.setParameter("token", "A".repeat(43));
        assertThatThrownBy(() -> resolver.resolveHandle(request)).isInstanceOf(InvalidPlayerSessionException.class);
        request.addHeader("Authorization", "bEaReR " + "A".repeat(43));
        assertThat(resolver.resolveHandle(request).playerId()).isEqualTo(player.id());
        request.addHeader("Authorization", "Bearer " + "A".repeat(43));
        assertThatThrownBy(() -> resolver.resolveHandle(request)).isInstanceOf(InvalidPlayerSessionException.class);
    }
}
