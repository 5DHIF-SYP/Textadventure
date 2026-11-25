package at.htl.textadventure.domain.player;

import java.util.Objects;
import java.util.UUID;

/** Server-assigned identity. The display name is never an authentication credential. */
public record PlayerIdentity(UUID id, String playerName) {
    public PlayerIdentity {
        Objects.requireNonNull(id);
        Objects.requireNonNull(playerName);
    }
}
