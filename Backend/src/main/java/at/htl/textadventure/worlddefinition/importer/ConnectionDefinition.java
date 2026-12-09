package at.htl.textadventure.worlddefinition.importer;

import at.htl.textadventure.domain.Direction;

/** An authored directed edge; reverse exits are never synthesized. */
public record ConnectionDefinition(String fromTileKey, Direction direction, String toTileKey,
                                   java.util.Optional<String> doorKey) {
    public ConnectionDefinition(String from, Direction direction, String to) {
        this(from, direction, to, java.util.Optional.empty());
    }
    public ConnectionDefinition { doorKey = java.util.Objects.requireNonNull(doorKey); }
}
