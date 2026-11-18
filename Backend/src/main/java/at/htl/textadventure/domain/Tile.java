package at.htl.textadventure.domain;

import java.util.Objects;

public record Tile(String key, String description, boolean walkable, boolean blocked) {

    public Tile {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Tile key must not be blank");
        }
        Objects.requireNonNull(description, "description must not be null");
    }
}
