package at.htl.textadventure.domain;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/** Builds a read-only description of a tile and its directly connected neighbors. */
public class TileLookRules {

    public Optional<TileLookResult> look(WorldMap world, String currentTileKey) {
        Objects.requireNonNull(world, "world must not be null");

        var currentTile = world.tile(currentTileKey);
        if (currentTile.isEmpty()) {
            return Optional.empty();
        }

        var surroundings = Arrays.stream(Direction.values())
                .map(direction -> new DirectionalTile(
                        direction,
                        world.destinationFrom(currentTileKey, direction).flatMap(world::tile)))
                .toList();

        return Optional.of(new TileLookResult(currentTile.get(), surroundings));
    }
}
