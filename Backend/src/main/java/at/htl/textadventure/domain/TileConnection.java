package at.htl.textadventure.domain;

import java.util.Objects;

public record TileConnection(String fromTileKey, Direction direction, String toTileKey) {

    public TileConnection {
        if (fromTileKey == null || fromTileKey.isBlank()) {
            throw new IllegalArgumentException("Connection source tile key must not be blank");
        }
        Objects.requireNonNull(direction, "direction must not be null");
        if (toTileKey == null || toTileKey.isBlank()) {
            throw new IllegalArgumentException("Connection destination tile key must not be blank");
        }
    }
}
