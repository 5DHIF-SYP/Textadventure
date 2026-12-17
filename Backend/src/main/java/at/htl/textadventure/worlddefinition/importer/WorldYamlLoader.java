package at.htl.textadventure.worlddefinition.importer;

import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.persistence.RoomDefinition;
import at.htl.textadventure.persistence.TileDefinition;
import at.htl.textadventure.persistence.WorldDefinition;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static at.htl.textadventure.worlddefinition.importer.WorldContentValidator.*;

/** Reads exactly two external UTF-8 documents. Other story files are never scanned. */
public class WorldYamlLoader {
    public static final int MAX_FILE_BYTES = 1_048_576;

    public ImportedWorld load(Path directory) {
        Map<?, ?> world = document(directory.resolve("world.yaml"), Set.of(1, 2));
        int worldVersion = integer(world.get("schemaVersion"), "world.yaml: schemaVersion");
        fields(world, "world.yaml", Set.of("schemaVersion", "worldKey", "name", "description", "startTileKey", "gameTime", "notes"));
        String key = text(world, "worldKey", "world.yaml", true);
        var definition = new WorldDefinition(key, text(world, "name", "world.yaml", true),
                text(world, "description", "world.yaml", false), text(world, "startTileKey", "world.yaml", true));
        if (world.containsKey("notes")) {
            for (Object note : list(world.get("notes"), "world.yaml: notes")) {
                require(note instanceof String, "world.yaml: notes entries must be strings");
            }
        }
        Optional<GameTimeDefinition> time = Optional.empty();
        if (world.containsKey("gameTime")) {
            var value = map(world.get("gameTime"), "world.yaml: gameTime");
            String scaleField = worldVersion == 1 ? "realSecondsPerGameMinute" : "realSecondsPerGameDay";
            fields(value, "world.yaml: gameTime", worldVersion == 1
                    ? Set.of("startDateTime", "realSecondsPerGameMinute")
                    : Set.of("startDateTime", "realSecondsPerGameDay", "scaleVersion"));
            try {
                String start = text(value, "startDateTime", "world.yaml: gameTime", true);
                Object scale = value.get(scaleField);
                require(scale instanceof Number && !(scale instanceof Double d && !Double.isFinite(d)),
                        "world.yaml: gameTime." + scaleField + " must be a finite number");
                BigDecimal secondsPerDay = new BigDecimal(scale.toString());
                if (worldVersion == 1) {
                    secondsPerDay = secondsPerDay.multiply(BigDecimal.valueOf(1440));
                }
                long scaleVersion = worldVersion == 1 ? 1 : positiveLong(value.get("scaleVersion"), "world.yaml: gameTime.scaleVersion");
                time = Optional.of(new GameTimeDefinition(LocalDateTime.parse(start), secondsPerDay, scaleVersion));
            } catch (java.time.DateTimeException | NumberFormatException invalid) {
                throw new ContentValidationException("world.yaml: gameTime requires an ISO local date/time and a positive finite scale", invalid);
            }
        }
        Map<?, ?> roomFile = document(directory.resolve("rooms.yaml"), Set.of(1));
        fields(roomFile, "rooms.yaml", Set.of("schemaVersion", "rooms"));
        List<RoomDefinition> rooms = new ArrayList<>();
        List<TileDefinition> tiles = new ArrayList<>();
        List<ConnectionDefinition> edges = new ArrayList<>();
        var entityRefs=new java.util.TreeMap<String,List<String>>();
        var roomEntries=list(roomFile.get("rooms"),"rooms.yaml: rooms");
        var authoredTiles=roomEntries.stream().map(raw -> map(raw,"room"))
                .flatMap(r -> list(r.get("tiles"),"room.tiles").stream()).map(raw -> map(raw,"tile").get("key"))
                .collect(java.util.stream.Collectors.toSet());
        // Any authored Main Hall position (current 25-21, earlier 28-21 / 29-24) identifies the merged campus.
        boolean retiredDemo=key.equals("main-world") && java.util.stream.Stream.of("main-hall-25-21","main-hall-28-21","main-hall-29-24").anyMatch(authoredTiles::contains)
                && !authoredTiles.contains("main-hall-0-0") && !authoredTiles.contains("main-hall-1-0");
        for (Object entry : roomEntries) {
            var room = map(entry, "rooms.yaml: room");
            fields(room, "rooms.yaml: room", Set.of("key", "name", "description", "tiles", "connections", "objectKeys", "npcKeys", "eventKeys"));
            String roomKey = text(room, "key", "rooms.yaml: room", true);
            String path = "rooms.yaml: room '" + roomKey + "'";
            rooms.add(new RoomDefinition(key, roomKey, text(room, "name", path, true), text(room, "description", path, false)));
            Set<String> localTiles = new java.util.HashSet<>();
            for (Object tileEntry : list(room.get("tiles"), path + ".tiles")) {
                var tile = map(tileEntry, path + ".tiles");
                fields(tile, path + ".tiles", Set.of("key", "x", "y", "z", "description", "walkable"));
                String tileKey = text(tile, "key", path + ".tile", true);
                String tilePath = path + ".tile '" + tileKey + "'";
                Object walkable = tile.containsKey("walkable") ? tile.get("walkable") : Boolean.TRUE;
                require(walkable instanceof Boolean, tilePath + ".walkable must be a boolean");
                tiles.add(new TileDefinition(key, tileKey, roomKey, integer(tile.get("x"), tilePath + ".x"),
                        integer(tile.get("y"), tilePath + ".y"), integer(tile.get("z"), tilePath + ".z"),
                        text(tile, "description", tilePath, false), (Boolean) walkable));
                localTiles.add(tileKey);
            }
            for (Object edgeEntry : list(room.get("connections"), path + ".connections")) {
                var edge = map(edgeEntry, path + ".connection");
                fields(edge, path + ".connection", Set.of("fromTileKey", "direction", "toTileKey", "doorKey"));
                String from = text(edge, "fromTileKey", path + ".connection", true);
                var door = edge.get("doorKey") == null ? Optional.<String>empty()
                        : Optional.of(text(edge, "doorKey", path + ".connection", true));
                Direction direction;
                try {
                    direction = Direction.valueOf(text(edge, "direction", path + ".connection", true));
                } catch (IllegalArgumentException invalid) {
                    throw new ContentValidationException(path + ": direction must be NORTH, EAST, SOUTH or WEST", invalid);
                }
                // The merged campus source retains precisely this orphaned demo exit. Its two
                // IDs survive in the archived upgrade, not as a playable campus connection.
                if(retiredDemo && roomKey.equals("eg-hallway") && from.equals("main-hall-1-0")
                        && direction==Direction.WEST && "main-hall-0-0".equals(edge.get("toTileKey")) && door.isEmpty()) continue;
                require(localTiles.contains(from), path + ": connection fromTileKey '" + from + "' is not in this room");
                edges.add(new ConnectionDefinition(from, direction, text(edge, "toTileKey", path + ".connection", true), door));
            }
            for (String reserved : List.of("objectKeys", "npcKeys", "eventKeys")) {
                if (room.containsKey(reserved)) {
                    var refs=list(room.get(reserved),path+"."+reserved).stream().map(v -> { require(v instanceof String && !((String)v).isBlank(),path+": "+reserved+" entries must be keys");return (String)v; }).toList();
                    require(new java.util.HashSet<>(refs).size()==refs.size(),path+": duplicate entity references");
                    entityRefs.put(roomKey+"\n"+reserved,refs);
                }
            }
        }
        String authoredSpawn=definition.startTileKey();
        if(tiles.stream().noneMatch(t -> t.tileKey().equals(authoredSpawn)) && rooms.stream().anyMatch(r -> authoredSpawn.equals(r.roomKey()+"-0-0"))) {
            var matches=rooms.stream().filter(r -> authoredSpawn.equals(r.roomKey()+"-0-0"))
                    .flatMap(r -> tiles.stream().filter(t -> t.roomKey().equals(r.roomKey()))).toList();
            require(matches.size()==1,"world.yaml: startTileKey legacy alias must identify one authored room tile");
            definition=new WorldDefinition(key,definition.name(),definition.description(),matches.getFirst().tileKey());
        }
        var result = new ImportedWorld(definition, rooms, tiles, edges, time,entityRefs);
        WorldContentValidator.validate(result);
        return result;
    }

    Map<?, ?> document(Path file, Set<Integer> versions) {
        try (var input = Files.newInputStream(file)) {
            byte[] bytes = input.readNBytes(MAX_FILE_BYTES + 1);
            require(bytes.length <= MAX_FILE_BYTES, file.getFileName() + ": file exceeds 1 MiB limit");
            String source = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            // Story schema 1 uses a bare '-' as an intentional description placeholder.
            // Treat only that exact scalar as text in memory; never rewrite the source file.
            source=source.replaceAll("(?m)^([\\t ]*description:)[\\t ]+-[\\t ]*(?=\\r?$)","$1 '-'");
            var options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            options.setMaxAliasesForCollections(0);
            options.setNestingDepthLimit(30);
            options.setCodePointLimit(MAX_FILE_BYTES);
            Object loaded = new Yaml(new SafeConstructor(options)).load(source);
            Map<?, ?> value = map(loaded, file.getFileName().toString());
            require(versions.contains(integer(value.get("schemaVersion"), file.getFileName() + ": schemaVersion")),
                    file.getFileName() + ": unsupported schemaVersion (supported: " + versions + ")");
            return value;
        } catch (ContentValidationException invalid) {
            throw invalid;
        } catch (IOException | org.yaml.snakeyaml.error.YAMLException invalid) {
            throw new ContentValidationException(file + ": cannot read one valid UTF-8 YAML document: " + invalid.getMessage(), invalid);
        }
    }

    static void fields(Map<?, ?> value, String path, Set<String> allowed) {
        for (Object key : value.keySet()) {
            require(key instanceof String && allowed.contains(key), path + ": unsupported field '" + key + "'");
        }
    }

    static Map<?, ?> map(Object value, String path) {
        require(value instanceof Map<?, ?>, path + " must be a mapping");
        return (Map<?, ?>) value;
    }

    static List<?> list(Object value, String path) {
        require(value instanceof List<?>, path + " must be a list");
        return (List<?>) value;
    }

    static String text(Map<?, ?> value, String field, String path, boolean nonblank) {
        Object text = value.get(field);
        require(text instanceof String, path + "." + field + " must be a string");
        if (nonblank) {
            requireText((String) text, path + "." + field);
        }
        return (String) text;
    }

    static int integer(Object value, String path) {
        require(value instanceof Integer || value instanceof Long || value instanceof java.math.BigInteger,
                path + " must be a 32-bit integer");
        try {
            return new java.math.BigInteger(value.toString()).intValueExact();
        } catch (ArithmeticException invalid) {
            throw new ContentValidationException(path + " is outside the 32-bit integer range", invalid);
        }
    }

    private static long positiveLong(Object value, String path) {
        require(value instanceof Integer || value instanceof Long || value instanceof java.math.BigInteger,
                path + " must be a positive 64-bit integer");
        try {
            long result = new java.math.BigInteger(value.toString()).longValueExact();
            require(result > 0, path + " must be positive");
            return result;
        } catch (ArithmeticException invalid) {
            throw new ContentValidationException(path + " is outside the positive 64-bit integer range", invalid);
        }
    }
}
