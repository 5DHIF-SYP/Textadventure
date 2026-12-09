package at.htl.textadventure.worlddefinition.importer;

import at.htl.textadventure.domain.Direction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.*;

class WorldYamlLoaderTest {
    @TempDir Path directory;
    private final WorldYamlLoader loader = new WorldYamlLoader();
    static final String WORLD = """
            schemaVersion: 1
            worldKey: test-world
            name: Test World
            description: TODO
            startTileKey: start
            gameTime:
              startDateTime: '2000-09-01T08:00:00'
              realSecondsPerGameMinute: 5
            notes: [Keep stable keys]
            """;
    static final String ROOMS = """
            schemaVersion: 1
            rooms:
            - key: hall
              name: Hall
              description: TODO
              tiles:
              - key: start
                x: 0
                y: 0
                z: 0
                description: Start
              - key: east
                x: 1
                y: 0
                z: 0
                description: East
              connections:
              - fromTileKey: start
                direction: EAST
                toTileKey: east
                doorKey: null
              objectKeys: []
              npcKeys: []
              eventKeys: []
            """;

    @BeforeEach
    void files() throws Exception {
        Files.writeString(directory.resolve("world.yaml"), WORLD);
        Files.writeString(directory.resolve("rooms.yaml"), ROOMS);
    }

    @Test
    @DisplayName("E12-05/E02-06: load fixture world/rooms with valid spawn and directed exits, without inventing reverse exits")
    void loadsFixtureContent() throws Exception {
        var example = loader.load(at.htl.textadventure.support.TestContent.gameplay());
        assertThat(example.world().worldKey()).isEqualTo("main-world");
        assertThat(example.rooms()).hasSize(1);
        assertThat(example.tiles()).hasSize(2).allMatch(tile -> tile.walkable());
        assertThat(example.connections()).containsExactly(
                new ConnectionDefinition("main-hall-0-0", Direction.EAST, "main-hall-1-0"),
                new ConnectionDefinition("main-hall-1-0", Direction.WEST, "main-hall-0-0"));
        assertThat(example.gameTime().orElseThrow().realSecondsPerGameDay()).isEqualByComparingTo("1200");
        // Only these two files are read; unrelated content can be edited independently.
        Files.writeString(directory.resolve("items.yaml"), "not: [valid YAML");
        assertThat(loader.load(directory).tiles()).hasSize(2);
    }

    @Test
    @DisplayName("E08-02/E12-05: world v2 preserves exact seconds-per-day and scale version; legacy v1 converts explicit units")
    void supportsClockSchemaWithoutUnitGuessing() throws Exception {
        var legacy = loader.load(directory).gameTime().orElseThrow();
        assertThat(legacy.realSecondsPerGameDay()).isEqualByComparingTo("7200");
        assertThat(legacy.scaleVersion()).isEqualTo(1);
        String v2 = WORLD.replace("schemaVersion: 1", "schemaVersion: 2")
                .replace("realSecondsPerGameMinute: 5", "realSecondsPerGameDay: 1200\n  scaleVersion: 2");
        Files.writeString(directory.resolve("world.yaml"), v2);
        var canonical = loader.load(directory).gameTime().orElseThrow();
        assertThat(canonical.realSecondsPerGameDay()).isEqualByComparingTo("1200");
        assertThat(canonical.scaleVersion()).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"legacy-field", "both-fields", "missing-version", "zero-version", "string-version", "overflow-version", "precision"})
    @DisplayName("E08-02/E12-05: world v2 rejects legacy/ambiguous units, invalid versions and rounded calendar origins")
    void rejectsInvalidV2ClockMetadata(String scenario) throws Exception {
        String v2 = WORLD.replace("schemaVersion: 1", "schemaVersion: 2")
                .replace("realSecondsPerGameMinute: 5", "realSecondsPerGameDay: 1200\n  scaleVersion: 1");
        v2 = switch (scenario) {
            case "legacy-field" -> v2.replace("realSecondsPerGameDay: 1200", "realSecondsPerGameMinute: 5");
            case "both-fields" -> v2.replace("scaleVersion: 1", "scaleVersion: 1\n  realSecondsPerGameMinute: 5");
            case "missing-version" -> v2.replace("  scaleVersion: 1\n", "");
            case "zero-version" -> v2.replace("scaleVersion: 1", "scaleVersion: 0");
            case "string-version" -> v2.replace("scaleVersion: 1", "scaleVersion: '1'");
            case "overflow-version" -> v2.replace("scaleVersion: 1", "scaleVersion: 9223372036854775808");
            case "precision" -> v2.replace("2000-09-01T08:00:00", "2000-09-01T08:00:00.000000001");
            default -> throw new AssertionError(scenario);
        };
        Files.writeString(directory.resolve("world.yaml"), v2);
        assertThatThrownBy(() -> loader.load(directory)).isInstanceOf(ContentValidationException.class).hasMessageContaining("gameTime");
    }

    @ParameterizedTest
    @ValueSource(strings = {"schema", "missing-name", "wrong-name-type", "duplicate-mapping", "unknown-field",
            "duplicate-room", "duplicate-tile", "duplicate-coordinates", "coordinate-type", "coordinate-range",
            "missing-spawn", "unwalkable-spawn", "walkable-type", "missing-target", "wrong-source-room",
            "duplicate-exit", "invalid-direction", "self-loop", "door", "npc-reference", "empty-rooms",
            "bad-date", "bad-scale", "infinite-scale", "string-scale", "multiple-documents", "java-tag", "room-schema"})
    @DisplayName("E12-05/E11-04: malformed or unsupported definitions fail with file/key diagnostics before persistence")
    void rejectsInvalidContent(String scenario) throws Exception {
        String world = WORLD;
        String rooms = ROOMS;
        String expected = "rooms.yaml";
        switch (scenario) {
            case "schema" -> { world = world.replace("schemaVersion: 1", "schemaVersion: 3"); expected = "world.yaml"; }
            case "missing-name" -> { world = world.replace("name: Test World\n", ""); expected = "world.yaml.name"; }
            case "wrong-name-type" -> { world = world.replace("name: Test World", "name: 42"); expected = "world.yaml.name"; }
            case "duplicate-mapping" -> { world += "worldKey: duplicate\n"; expected = "world.yaml"; }
            case "unknown-field" -> { world += "runtimePosition: hidden\n"; expected = "unsupported field"; }
            case "duplicate-room" -> rooms += ROOMS.substring(ROOMS.indexOf("- key: hall"));
            case "duplicate-tile" -> rooms = rooms.replace("key: east", "key: start");
            case "duplicate-coordinates" -> rooms = rooms.replace("x: 1", "x: 0");
            case "coordinate-type" -> rooms = rooms.replace("x: 1", "x: '1'");
            case "coordinate-range" -> rooms = rooms.replace("x: 1", "x: 2147483648");
            case "missing-spawn" -> { world = world.replace("startTileKey: start", "startTileKey: missing"); expected = "startTileKey"; }
            case "unwalkable-spawn" -> rooms = rooms.replace("description: Start", "description: Start\n    walkable: false");
            case "walkable-type" -> rooms = rooms.replace("description: Start", "description: Start\n    walkable: 'true'");
            case "missing-target" -> rooms = rooms.replace("toTileKey: east", "toTileKey: missing");
            case "wrong-source-room" -> rooms = rooms.replace("fromTileKey: start", "fromTileKey: missing");
            case "duplicate-exit" -> rooms = rooms.replace("  objectKeys:", "  objectKeys:"); // Appended below at the connection list.
            case "invalid-direction" -> rooms = rooms.replace("direction: EAST", "direction: UP");
            case "self-loop" -> rooms = rooms.replace("toTileKey: east", "toTileKey: start");
            case "door" -> rooms = rooms.replace("doorKey: null", "doorKey: locked-door");
            case "npc-reference" -> rooms = rooms.replace("npcKeys: []", "npcKeys: [teacher]");
            case "empty-rooms" -> rooms = "schemaVersion: 1\nrooms: []\n";
            case "bad-date" -> { world = world.replace("2000-09-01T08:00:00", "not-a-date"); expected = "gameTime"; }
            case "bad-scale" -> { world = world.replace("realSecondsPerGameMinute: 5", "realSecondsPerGameMinute: 0"); expected = "gameTime"; }
            case "infinite-scale" -> { world = world.replace("realSecondsPerGameMinute: 5", "realSecondsPerGameMinute: .inf"); expected = "gameTime"; }
            case "string-scale" -> { world = world.replace("realSecondsPerGameMinute: 5", "realSecondsPerGameMinute: '5'"); expected = "gameTime"; }
            case "multiple-documents" -> { world += "---\nother: document\n"; expected = "world.yaml"; }
            case "java-tag" -> { world = "!!java.net.URL ['https://example.invalid']"; expected = "world.yaml"; }
            case "room-schema" -> rooms = rooms.replace("schemaVersion: 1", "schemaVersion: true");
            default -> throw new AssertionError(scenario);
        }
        if (scenario.equals("duplicate-exit")) {
            rooms = rooms.replace("  objectKeys: []", "  - fromTileKey: start\n    direction: EAST\n    toTileKey: east\n  objectKeys: []");
        }
        if (scenario.equals("unwalkable-spawn")) {
            expected = "startTileKey";
        }
        Files.writeString(directory.resolve("world.yaml"), world);
        Files.writeString(directory.resolve("rooms.yaml"), rooms);
        assertThatThrownBy(() -> loader.load(directory)).isInstanceOf(ContentValidationException.class).hasMessageContaining(expected);
    }

    @Test
    @DisplayName("E12-05: cross-room connections are allowed only when the source is declared in its owning room")
    void crossRoomConnection() throws Exception {
        String annex = """
                - key: annex
                  name: Annex
                  description: TODO
                  tiles:
                  - key: annex-tile
                    x: 2
                    y: 0
                    z: 0
                    description: Annex
                  connections: []
                """;
        Files.writeString(directory.resolve("rooms.yaml"), ROOMS.replace("toTileKey: east", "toTileKey: annex-tile") + annex);
        assertThat(loader.load(directory).connections().getFirst().toTileKey()).isEqualTo("annex-tile");
        Files.writeString(directory.resolve("rooms.yaml"), ROOMS.replace("fromTileKey: start", "fromTileKey: annex-tile") + annex);
        assertThatThrownBy(() -> loader.load(directory)).hasMessageContaining("not in this room");
    }

    @Test
    @DisplayName("E12-05/NFR-06: bounded UTF-8 input and missing files produce actionable diagnostics")
    void boundsAndMissingFiles() throws Exception {
        Files.writeString(directory.resolve("world.yaml"), " ".repeat(WorldYamlLoader.MAX_FILE_BYTES + 1));
        assertThatThrownBy(() -> loader.load(directory)).hasMessageContaining("1 MiB");
        Files.write(directory.resolve("world.yaml"), new byte[] {(byte) 0xff});
        assertThatThrownBy(() -> loader.load(directory)).hasMessageContaining("UTF-8");
        Files.delete(directory.resolve("world.yaml"));
        assertThatThrownBy(() -> loader.load(directory)).hasMessageContaining("world.yaml");
    }
}
