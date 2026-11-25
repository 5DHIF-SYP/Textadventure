package at.htl.textadventure.persistence;

/** Definition coordinates are world-relative. Dynamic blocking is not a definition field. */
public record TileDefinition(String worldKey, String tileKey, String roomKey,
                             int x, int y, int z, String description, boolean walkable) {
}
