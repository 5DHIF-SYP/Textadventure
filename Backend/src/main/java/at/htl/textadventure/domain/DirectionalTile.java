package at.htl.textadventure.domain;

import java.util.Objects;
import java.util.Optional;

public record DirectionalTile(Direction direction, Optional<Tile> tile) {

    public DirectionalTile {
        Objects.requireNonNull(direction, "direction must not be null");
        Objects.requireNonNull(tile, "tile must not be null");
    }
}
