package at.htl.textadventure.worlddefinition.importer;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.application.WorldDefinitionSync;
import at.htl.textadventure.application.WorldTransactions;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.persistence.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;

@Testcontainers
class WorldDefinitionSyncIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    static ConfigurableApplicationContext context;
    @TempDir Path directory;
    private WorldDefinitionSync sync;
    private WorldDefinitionRepository definitions;
    private WorldImportRepository imports;
    private PlayerStateRepository players;
    private JdbcTemplate jdbc;
    private TransactionTemplate transaction;
    private ImportedWorld original;

    @BeforeAll static void start() { context = startApplication(); }
    @AfterAll static void stop() { if (context != null) context.close(); }

    @BeforeEach
    void fixture() throws Exception {
        bind();
        // TEST ONLY: this class owns a disposable PostgreSQL container, never a configured/local database.
        jdbc.execute("TRUNCATE TABLE world_definition, player_identity CASCADE");
        Files.writeString(directory.resolve("world.yaml"), WorldYamlLoaderTest.WORLD);
        Files.writeString(directory.resolve("rooms.yaml"), WorldYamlLoaderTest.ROOMS);
        original = new WorldYamlLoader().load(directory);
    }

    @Test
    @DisplayName("E12-05/E11-01/E02-06: first/repeated import and explicit player initialization preserve progress and sessions")
    void firstImportAndReinitializationPreserveRuntimeState() {
        sync.synchronize(original);
        sync.synchronize(original);
        assertThat(count("world_definition")).isEqualTo(1);
        assertThat(count("room_definition")).isEqualTo(1);
        assertThat(count("tile_definition")).isEqualTo(2);
        assertThat(count("tile_connection_definition")).isEqualTo(1);
        assertThat(count("shared_world")).isEqualTo(1);
        assertThat(count("player_state")).isZero();
        var sessions = context.getBean(PlayerSessionService.class);
        var session = sessions.create("Explorer");
        var first = sync.initializePlayer("test-world", session.player());
        assertThat(first.currentTileKey()).isEqualTo("start");
        var saved = context.getBean(WorldTransactions.class).inWorld("test-world", world ->
                players.savePosition(first.playerId(), world.worldKey(), "east", first.version()));
        sync.synchronize(original);
        assertThat(sync.initializePlayer("test-world", session.player())).isEqualTo(saved);
        assertThat(sessions.authenticate(session.token()).player()).isEqualTo(session.player());
        assertThat(players.findById(first.playerId())).contains(saved);
        assertThat(time().realSecondsPerGameDay()).isEqualByComparingTo("7200");
    }

    @Test
    @DisplayName("E12-02/E12-05: definition updates and coordinate swaps are atomic without changing runtime positions")
    void appliesSafeUpdatesIncludingCoordinateSwaps() {
        sync.synchronize(original);
        var session = context.getBean(PlayerSessionService.class).create("Explorer");
        var first = sync.initializePlayer("test-world", session.player());
        var tiles = original.tiles().stream().map(tile -> new TileDefinition(tile.worldKey(), tile.tileKey(), tile.roomKey(),
                1 - tile.x(), tile.y(), tile.z(), "Updated " + tile.description(), tile.walkable())).toList();
        var updated = new ImportedWorld(new WorldDefinition("test-world", "Updated world", "New text", "east"),
                List.of(new RoomDefinition("test-world", "hall", "Updated hall", "New room text")), tiles,
                List.of(original.connections().getFirst(), new ConnectionDefinition("east", Direction.WEST, "start")), original.gameTime());
        sync.synchronize(updated);
        assertThat(definitions.findWorld("test-world").orElseThrow().name()).isEqualTo("Updated world");
        assertThat(definitions.findRoom("test-world", "hall").orElseThrow().name()).isEqualTo("Updated hall");
        assertThat(definitions.findTile("test-world", "start").orElseThrow().x()).isEqualTo(1);
        assertThat(definitions.findTile("test-world", "east").orElseThrow().x()).isZero();
        assertThat(count("tile_connection_definition")).isEqualTo(2);
        assertThat(players.findById(first.playerId())).contains(first);
        var newcomer = context.getBean(PlayerSessionService.class).create("Next");
        assertThat(sync.initializePlayer("test-world", newcomer.player()).currentTileKey()).isEqualTo("east");
    }

    @Test
    @DisplayName("E11-01/E12-05: map edits drop tiles and exits by relocating runtime positions inside the same room")
    void relocatesPlayersFromRemovedTilesAndDropsStaleExits() {
        sync.synchronize(original);
        var session = context.getBean(PlayerSessionService.class).create("Explorer");
        var first = sync.initializePlayer("test-world", session.player());
        var onEast = context.getBean(WorldTransactions.class).inWorld("test-world", world ->
                players.savePosition(first.playerId(), world.worldKey(), "east", first.version()));
        var start = original.tiles().stream().filter(tile -> tile.tileKey().equals("start")).findFirst().orElseThrow();
        var revised = new ImportedWorld(original.world(), original.rooms(), List.of(start), List.of(), original.gameTime());

        sync.synchronize(revised);

        assertThat(definitions.findTile("test-world", "east")).isEmpty();
        assertThat(count("tile_connection_definition")).isZero();
        var moved = players.findById(first.playerId()).orElseThrow();
        assertThat(moved.currentTileKey()).isEqualTo("start");
        assertThat(moved.version()).isEqualTo(onEast.version() + 1);
        assertThat(context.getBean(PlayerSessionService.class).authenticate(session.token()).player()).isEqualTo(session.player());
        sync.synchronize(revised);
        assertThat(players.findById(first.playerId())).contains(moved);
    }

    @Test
    @DisplayName("E11-01/E12-05: relocation picks the nearest walkable tile of the same room")
    void relocationTargetsNearestTileOfSameRoom() {
        var stored = List.of(tile("gone", "hall", 5, 5, 0, true), tile("lost", "annex", 0, 0, 0, true));
        var authored = List.of(tile("far", "hall", 0, 0, 0, true), tile("near", "hall", 5, 7, 0, true),
                tile("blocked", "hall", 5, 6, 0, false), tile("annex-new", "annex", 9, 9, 0, true));
        assertThat(WorldDefinitionSync.relocations(stored, authored)).containsExactly(
                entry("gone", "near"), entry("lost", "annex-new"));
        assertThatThrownBy(() -> WorldDefinitionSync.relocations(stored, List.of(tile("near", "hall", 5, 7, 0, true))))
                .isInstanceOf(ContentValidationException.class).hasMessageContaining("annex");
    }

    private static TileDefinition tile(String key, String room, int x, int y, int z, boolean walkable) {
        return new TileDefinition("test-world", key, room, x, y, z, "Text", walkable);
    }

    @ParameterizedTest
    @ValueSource(strings = {"world", "room", "time"})
    @DisplayName("E11-01/E12-05: removed/renamed identities fail before upserts rather than stranding runtime references")
    void rejectsUnsafeRemovals(String kind) {
        ImportedWorld before = original;
        if (kind.equals("room")) {
            var rooms = new ArrayList<>(original.rooms());
            rooms.add(new RoomDefinition("test-world", "annex", "Annex", "Text"));
            var tiles = new ArrayList<>(original.tiles());
            tiles.add(new TileDefinition("test-world", "annex", "annex", 2, 0, 0, "Annex", true));
            before = new ImportedWorld(original.world(), rooms, tiles, original.connections(), original.gameTime());
        }
        sync.synchronize(before);
        ImportedWorld candidate = switch (kind) {
            case "world" -> new ImportedWorld(new WorldDefinition("renamed", "World", "Text", "start"),
                    original.rooms().stream().map(room -> new RoomDefinition("renamed", room.roomKey(), room.name(), room.description())).toList(),
                    original.tiles().stream().map(tile -> new TileDefinition("renamed", tile.tileKey(), tile.roomKey(), tile.x(), tile.y(), tile.z(), tile.description(), tile.walkable())).toList(),
                    original.connections(), original.gameTime());
            case "room" -> original;
            case "time" -> new ImportedWorld(original.world(), original.rooms(), original.tiles(), original.connections(), Optional.empty());
            default -> throw new AssertionError(kind);
        };
        assertThatThrownBy(() -> sync.synchronize(candidate)).isInstanceOf(ContentValidationException.class)
                .hasMessageContaining("migration");
        assertThat(definitions.findWorld("test-world")).contains(original.world());
        assertThat(count("world_definition")).isEqualTo(1);
        assertThat(count("tile_connection_definition")).isEqualTo(1);
        assertThat(time().realSecondsPerGameDay()).isEqualByComparingTo("7200");
    }

    @Test
    @DisplayName("E11-04: a later SQL failure rolls back earlier world/tile updates")
    void rollsBackEntireSynchronization() {
        sync.synchronize(original);
        jdbc.execute("""
                CREATE FUNCTION reject_test_edge() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN IF NEW.from_tile_key = 'east' THEN RAISE EXCEPTION 'rejected test edge'; END IF;
                RETURN NEW; END $$
                """);
        jdbc.execute("CREATE TRIGGER reject_edge BEFORE INSERT ON tile_connection_definition FOR EACH ROW EXECUTE FUNCTION reject_test_edge()");
        try {
            var candidate = new ImportedWorld(new WorldDefinition("test-world", "Must roll back", "Changed", "start"),
                    original.rooms(), original.tiles(), List.of(original.connections().getFirst(),
                    new ConnectionDefinition("east", Direction.WEST, "start")), original.gameTime());
            assertThatThrownBy(() -> sync.synchronize(candidate)).isInstanceOf(DataAccessException.class);
            assertThat(definitions.findWorld("test-world")).contains(original.world());
            assertThat(count("tile_connection_definition")).isEqualTo(1);
        } finally {
            jdbc.execute("DROP TRIGGER reject_edge ON tile_connection_definition");
            jdbc.execute("DROP FUNCTION reject_test_edge()");
        }
    }

    @Test
    @DisplayName("E02-06/E11-04: invalid spawn/reference snapshots cannot bypass import validation")
    void rejectsInvalidTypedSnapshot() {
        var invalid = new ImportedWorld(new WorldDefinition("test-world", "World", "Text", "missing"),
                original.rooms(), original.tiles(), original.connections(), original.gameTime());
        assertThatThrownBy(() -> sync.synchronize(invalid)).hasMessageContaining("startTileKey");
        assertThat(count("world_definition")).isZero();
        assertThat(count("shared_world")).isZero();
    }

    @Test
    @DisplayName("E02-06: player initialization rejects an invalid stored spawn without creating runtime state")
    void rejectsInvalidStoredSpawn() {
        sync.synchronize(original);
        transaction.executeWithoutResult(status -> definitions.upsertTile(new TileDefinition("test-world", "start", "hall", 0, 0, 0, "Start", false)));
        var identity = context.getBean(PlayerSessionService.class).create("Explorer").player();
        assertThatThrownBy(() -> sync.initializePlayer("test-world", identity)).hasMessageContaining("spawn");
        assertThat(players.findById(identity.id())).isEmpty();
    }

    @Test
    @DisplayName("E11-03/E12-05: definitions, connections and actual player progress survive restart/reimport")
    void restartPreservesState() {
        sync.synchronize(original);
        var session = context.getBean(PlayerSessionService.class).create("Explorer");
        var first = sync.initializePlayer("test-world", session.player());
        var saved = context.getBean(WorldTransactions.class).inWorld("test-world", world ->
                players.savePosition(first.playerId(), world.worldKey(), "east", first.version()));
        context.close();
        context = startApplication();
        bind();
        sync.synchronize(original);
        assertThat(sync.initializePlayer("test-world", session.player())).isEqualTo(saved);
        List<ConnectionDefinition> restored = transaction.execute(status -> imports.connections("test-world"));
        assertThat(restored).containsExactlyElementsOf(original.connections());
        assertThat(context.getBean(Flyway.class).info().applied()).hasSize(9);
        assertThat(context.getBean(PlayerSessionService.class).authenticate(session.token()).player()).isEqualTo(session.player());
    }

    @Test
    @DisplayName("E11-04/E12-05: concurrent first imports serialize before a runtime-world lock row exists")
    void concurrentFirstImportsAreIdempotent() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> sync.synchronize(original));
            var second = pool.submit(() -> sync.synchronize(original));
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
            assertThat(count("shared_world")).isEqualTo(1);
            assertThat(count("tile_definition")).isEqualTo(2);
            assertThat(count("tile_connection_definition")).isEqualTo(1);
        } finally { pool.shutdownNow(); }
    }

    @Test
    @DisplayName("E11-01/E11-04: import waits for an in-flight world transaction and preserves its saved position")
    void importCoordinatesWithWorldTransactions() throws Exception {
        sync.synchronize(original);
        var identity = context.getBean(PlayerSessionService.class).create("Explorer").player();
        var player = sync.initializePlayer("test-world", identity);
        var pool = Executors.newFixedThreadPool(2);
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var attempting = new CountDownLatch(1);
        try {
            var action = pool.submit(() -> context.getBean(WorldTransactions.class).inWorld("test-world", world -> {
                locked.countDown();
                await(release);
                return players.savePosition(player.playerId(), "test-world", "east", player.version());
            }));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            var importing = pool.submit(() -> { attempting.countDown(); sync.synchronize(original); });
            assertThat(attempting.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(importing.isDone()).isFalse();
            release.countDown();
            var saved = action.get(15, TimeUnit.SECONDS);
            importing.get(15, TimeUnit.SECONDS);
            assertThat(players.findById(player.playerId())).contains(saved);
        } finally { release.countDown(); pool.shutdownNow(); }
    }

    private int count(String table) { return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class); }
    private GameTimeDefinition time() { return transaction.execute(status -> imports.gameTime("test-world").orElseThrow()); }
    private void bind() {
        sync = context.getBean(WorldDefinitionSync.class);
        definitions = context.getBean(WorldDefinitionRepository.class);
        imports = context.getBean(WorldImportRepository.class);
        players = context.getBean(PlayerStateRepository.class);
        jdbc = context.getBean(JdbcTemplate.class);
        transaction = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
    }
    private static ConfigurableApplicationContext startApplication() {
        return new SpringApplicationBuilder(TextadventureApplication.class).web(WebApplicationType.NONE).run(
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(), "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(), "--logging.level.root=WARN", "--spring.main.banner-mode=off");
    }
    private static void await(CountDownLatch latch) {
        try { if (!latch.await(10, TimeUnit.SECONDS)) throw new AssertionError("Timed out"); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IllegalStateException(interrupted); }
    }
}
