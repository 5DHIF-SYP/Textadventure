package at.htl.textadventure.application.session;

import at.htl.textadventure.domain.player.PlayerIdentity;

import java.time.Instant;

/** The secret is returned once on creation and must never be logged. */
public record IssuedPlayerSession(PlayerIdentity player, String token, Instant expiresAt, boolean admin) {
    public IssuedPlayerSession(PlayerIdentity player, String token, Instant expiresAt) {
        this(player, token, expiresAt, false);
    }
    @Override
    public String toString() {
        return "IssuedPlayerSession[token=REDACTED, expiresAt=" + expiresAt + "]";
    }
}
