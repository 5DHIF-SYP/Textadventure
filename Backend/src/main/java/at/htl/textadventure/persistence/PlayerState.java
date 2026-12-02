package at.htl.textadventure.persistence;

import java.util.UUID;

/** Internal persistence snapshot. This is not an authorized HTTP view or a session credential. */
public record PlayerState(UUID playerId, String worldKey, String displayName,
                          String currentTileKey, long version) {
}
