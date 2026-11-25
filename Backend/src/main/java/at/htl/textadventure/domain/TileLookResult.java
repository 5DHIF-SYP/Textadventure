package at.htl.textadventure.domain;

import java.util.List;
import java.util.Objects;

public record TileLookResult(Tile currentTile, List<DirectionalTile> surroundings) {

    public TileLookResult {
        Objects.requireNonNull(currentTile, "currentTile must not be null");
        surroundings = List.copyOf(surroundings);
        if (surroundings.size() != Direction.values().length) {
            throw new IllegalArgumentException("A tile look must describe all four directions");
        }
    }
}
