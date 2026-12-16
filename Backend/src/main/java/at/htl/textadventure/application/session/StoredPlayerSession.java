package at.htl.textadventure.application.session;

import at.htl.textadventure.domain.player.PlayerIdentity;

import java.time.Instant;

public record StoredPlayerSession(PlayerIdentity player, Instant expiresAt, boolean admin) {
    public StoredPlayerSession(PlayerIdentity player, Instant expiresAt) {
        this(player, expiresAt, false);
    }
}
