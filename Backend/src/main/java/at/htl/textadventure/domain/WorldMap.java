package at.htl.textadventure.domain;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Immutable world definitions used by game rules; this is not runtime player state. */
public final class WorldMap {

    private final Map<String, Tile> tiles;
    private final Map<Exit, String> destinations;

    public WorldMap(Collection<Tile> tiles, Collection<TileConnection> connections) {
        Objects.requireNonNull(tiles, "tiles must not be null");
        Objects.requireNonNull(connections, "connections must not be null");

        Map<String, Tile> tileDefinitions = new HashMap<>();
        for (Tile tile : tiles) {
            Objects.requireNonNull(tile, "tile must not be null");
            if (tileDefinitions.putIfAbsent(tile.key(), tile) != null) {
                throw new IllegalArgumentException("Duplicate tile key: " + tile.key());
            }
        }

        Map<Exit, String> exits = new HashMap<>();
        for (TileConnection connection : connections) {
            Objects.requireNonNull(connection, "connection must not be null");
            Exit exit = new Exit(connection.fromTileKey(), connection.direction());
            if (exits.putIfAbsent(exit, connection.toTileKey()) != null) {
                throw new IllegalArgumentException("Duplicate tile connection: " + exit);
            }
        }

        this.tiles = Map.copyOf(tileDefinitions);
        this.destinations = Map.copyOf(exits);
    }

    public Optional<Tile> tile(String key) {
        if (key == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(tiles.get(key));
    }

    public Optional<String> destinationFrom(String tileKey, Direction direction) {
        return Optional.ofNullable(destinations.get(new Exit(tileKey, direction)));
    }

    private record Exit(String tileKey, Direction direction) {
    }
}
