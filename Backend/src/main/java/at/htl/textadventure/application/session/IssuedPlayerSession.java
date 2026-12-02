package at.htl.textadventure.application.session;

import at.htl.textadventure.domain.player.PlayerIdentity;

import java.time.Instant;

/** The secret is returned once on creation and must never be logged. */
public record IssuedPlayerSession(PlayerIdentity player, String token, Instant expiresAt) {
    @Override
    public String toString() {
        return "IssuedPlayerSession[token=REDACTED, expiresAt=" + expiresAt + "]";
    }
}
