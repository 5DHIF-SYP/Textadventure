package at.htl.textadventure.domain;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Validates a one-tile move without changing player or world state. */
public class MovementRules {

    public MovementResult move(WorldMap world, String currentTileKey, Direction direction,
                               Set<String> occupiedTileKeys) {
        Objects.requireNonNull(world, "world must not be null");
        Objects.requireNonNull(direction, "direction must not be null");
        Objects.requireNonNull(occupiedTileKeys, "occupiedTileKeys must not be null");

        if (world.tile(currentTileKey).isEmpty()) {
            return rejected(MovementResult.Outcome.CURRENT_TILE_MISSING);
        }

        var destinationKey = world.destinationFrom(currentTileKey, direction);
        if (destinationKey.isEmpty()) {
            return rejected(MovementResult.Outcome.NO_CONNECTION);
        }

        var destination = world.tile(destinationKey.get());
        if (destination.isEmpty()) {
            return rejected(MovementResult.Outcome.DESTINATION_TILE_MISSING);
        }
        if (!destination.get().walkable()) {
            return rejected(MovementResult.Outcome.DESTINATION_NOT_WALKABLE);
        }
        if (destination.get().blocked()) {
            return rejected(MovementResult.Outcome.DESTINATION_BLOCKED);
        }
        if (occupiedTileKeys.contains(destination.get().key())) {
            return rejected(MovementResult.Outcome.COLLISION);
        }

        return new MovementResult(MovementResult.Outcome.MOVED, destination);
    }

    private MovementResult rejected(MovementResult.Outcome outcome) {
        return new MovementResult(outcome, Optional.empty());
    }
}
