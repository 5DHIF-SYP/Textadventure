package at.htl.textadventure.persistence;

/** Authored definition snapshot, not mutable runtime state. Keys come from YAML. */
public record WorldDefinition(String worldKey, String name, String description, String startTileKey) {
}
