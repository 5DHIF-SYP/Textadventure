package at.htl.textadventure.worlddefinition.importer;

import at.htl.textadventure.persistence.TileDefinition;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

/** Definition/reference validation, not movement or interaction execution. */
public final class WorldContentValidator {
    private WorldContentValidator() {
    }

    public static void validate(ImportedWorld content) {
        String worldKey = content.world().worldKey();
        requireText(worldKey, "world.yaml: worldKey");
        requireText(content.world().name(), "world.yaml: name");
        requireText(content.world().startTileKey(), "world.yaml: startTileKey");
        require(content.world().description() != null, "world.yaml: description must be a string");
        require(!content.rooms().isEmpty(), "rooms.yaml: rooms must not be empty");
        Set<String> rooms = new HashSet<>();
        for (var room : content.rooms()) {
            requireText(room.roomKey(), "rooms.yaml: room key");
            requireText(room.name(), "rooms.yaml: room '" + room.roomKey() + "' name");
            require(room.description() != null, "rooms.yaml: room '" + room.roomKey() + "' description is required");
            require(worldKey.equals(room.worldKey()), "rooms.yaml: room '" + room.roomKey() + "' belongs to another world");
            require(rooms.add(room.roomKey()), "rooms.yaml: duplicate room key '" + room.roomKey() + "'");
        }
        var tiles = new HashMap<String, TileDefinition>();
        Set<Coordinates> coordinates = new HashSet<>();
        Set<String> populatedRooms = new HashSet<>();
        for (var tile : content.tiles()) {
            requireText(tile.tileKey(), "rooms.yaml: tile key");
            require(worldKey.equals(tile.worldKey()) && rooms.contains(tile.roomKey()),
                    "rooms.yaml: tile '" + tile.tileKey() + "' has an invalid world/room association");
            require(tile.description() != null, "rooms.yaml: tile '" + tile.tileKey() + "' description is required");
            require(tiles.putIfAbsent(tile.tileKey(), tile) == null, "rooms.yaml: duplicate tile key '" + tile.tileKey() + "'");
            require(coordinates.add(new Coordinates(tile.x(), tile.y(), tile.z())),
                    "rooms.yaml: duplicate world coordinates at tile '" + tile.tileKey() + "'");
            populatedRooms.add(tile.roomKey());
        }
        require(populatedRooms.containsAll(rooms), "rooms.yaml: each room must contain at least one tile");
        var spawn = tiles.get(content.world().startTileKey());
        require(spawn != null && spawn.walkable(), "world.yaml: startTileKey must reference an existing walkable tile");
        Set<Exit> exits = new HashSet<>();
        for (var edge : content.connections()) {
            require(edge.direction() != null, "rooms.yaml: connection direction is required");
            require(tiles.containsKey(edge.fromTileKey()) && tiles.containsKey(edge.toTileKey()),
                    "rooms.yaml: connection '" + edge.fromTileKey() + "' -> '" + edge.toTileKey() + "' references a missing tile");
            require(!edge.fromTileKey().equals(edge.toTileKey()), "rooms.yaml: a connection cannot target its own tile");
            require(exits.add(new Exit(edge.fromTileKey(), edge.direction().name())),
                    "rooms.yaml: duplicate exit '" + edge.fromTileKey() + "' " + edge.direction());
        }
        content.gameTime().ifPresent(time -> {
            require(time.startDateTime() != null, "world.yaml: gameTime.startDateTime is required");
            require(time.realSecondsPerGameDay() != null && time.realSecondsPerGameDay().signum() > 0,
                    "world.yaml: gameTime.realSecondsPerGameDay must be positive");
            require(time.scaleVersion() > 0, "world.yaml: gameTime.scaleVersion must be positive");
            require(time.startDateTime().getNano() % 1000 == 0,
                    "world.yaml: gameTime.startDateTime requires microsecond precision");
        });
    }

    static void require(boolean valid, String message) {
        if (!valid) {
            throw new ContentValidationException(message);
        }
    }

    static void requireText(String value, String path) {
        require(value != null && !value.isBlank() && value.equals(value.strip())
                && value.codePoints().noneMatch(Character::isISOControl), path + " must be nonblank text without surrounding whitespace or control characters");
    }

    private record Coordinates(int x, int y, int z) { }
    private record Exit(String from, String direction) { }
}
