package at.htl.textadventure.domain;

import java.util.Objects;
import java.util.Optional;

public record MovementResult(Outcome outcome, Optional<Tile> destination) {

    public MovementResult {
        Objects.requireNonNull(outcome, "outcome must not be null");
        Objects.requireNonNull(destination, "destination must not be null");
        if ((outcome == Outcome.MOVED) != destination.isPresent()) {
            throw new IllegalArgumentException("Only a successful move has a destination tile");
        }
    }

    public enum Outcome {
        MOVED,
        CURRENT_TILE_MISSING,
        NO_CONNECTION,
        DESTINATION_TILE_MISSING,
        DESTINATION_NOT_WALKABLE,
        DESTINATION_BLOCKED,
        COLLISION
    }
}
