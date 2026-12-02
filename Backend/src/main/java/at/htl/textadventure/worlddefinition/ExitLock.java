package at.htl.textadventure.worlddefinition;

import at.htl.textadventure.domain.Direction;

import java.util.Objects;

/**
 * A locked passage (E03-03): leaving {@code fromTileKey} in {@code direction} needs
 * {@code requiredItemKey} in the inventory (E03-04).
 *
 * <p>Comes from {@code connections[].doorKey} in {@code rooms.yaml}. What exactly {@code doorKey}
 * points to still has to be confirmed with the story team; see {@code Backend/API.md}.
 */
public record ExitLock(String fromTileKey, Direction direction, String requiredItemKey) {

    public ExitLock {
        Keys.require(fromTileKey, "lock fromTileKey");
        Objects.requireNonNull(direction, "lock direction must not be null");
        Keys.require(requiredItemKey, "lock requiredItemKey");
    }
}
