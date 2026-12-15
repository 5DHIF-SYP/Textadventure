package at.htl.textadventure.persistence;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.application.WorldTransactions;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class PersistenceIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    private static ConfigurableApplicationContext context;
    private WorldDefinitionRepository definitions;
    private SharedWorldRepository worlds;
    private PlayerStateRepository players;
    private WorldTransactions worldTransactions;
    private TransactionTemplate transaction;
    private JdbcTemplate jdbc;
    private String worldKey;
    private UUID playerId;

    @Test
    @DisplayName("NFR-12/E11-04: console diagnostics distinguish real commits from outer-transaction rollbacks")
    void logsActualTransactionCompletionWithOriginalCommandContext() {
        try (var logs = new at.htl.textadventure.logging.RecordedLogs();
             var ignored = at.htl.textadventure.logging.LogContext.command(playerId)) {
            String commandId = org.slf4j.MDC.get("commandId");
            worldTransactions.inWorld(worldKey, world -> players.savePosition(playerId, worldKey, "east", 0));
            assertThat(logs.events("transaction.completed")).singleElement().satisfies(event -> {
                assertThat(event.getFormattedMessage()).contains("outcome=COMMITTED");
                assertThat(event.getMDCPropertyMap()).containsEntry("commandId", commandId);
            });
            logs.list.clear();
            assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                worldTransactions.inWorld(worldKey, world -> players.savePosition(playerId, worldKey, "start", 1));
                assertThat(logs.events("transaction.completed")).isEmpty();
                throw new IllegalStateException("force rollback");
            })).isInstanceOf(IllegalStateException.class);
            assertThat(logs.events("transaction.completed")).singleElement().satisfies(event -> {
                assertThat(event.getFormattedMessage()).contains("outcome=ROLLED_BACK");
                assertThat(event.getMDCPropertyMap()).containsEntry("commandId", commandId);
            });
            assertThat(players.findById(playerId).orElseThrow().currentTileKey()).isEqualTo("east");
        }
    }

    @BeforeAll
    static void start() {
        context = startApplication();
    }

    @AfterAll
    static void stop() {
        if (context != null) {
            context.close();
        }
    }

    @BeforeEach
    void initialize() {
        bindRepositories();
        worldKey = "test-" + UUID.randomUUID();
        playerId = UUID.randomUUID();
        createWorld(worldKey);
        transaction.executeWithoutResult(status -> players.createIfAbsent(playerId, worldKey, "Player", "start"));
    }

    @Test
    @DisplayName("E12-01/E12-02: production schema maps world, room, tile and player snapshots")
    void persistsAndRestoresSnapshots() {
        assertThat(definitions.findWorld(worldKey)).contains(new WorldDefinition(worldKey, "World", "World text", "start"));
        assertThat(definitions.findRoom(worldKey, "hall")).contains(new RoomDefinition(worldKey, "hall", "Hall", "Room text"));
        assertThat(definitions.findTile(worldKey, "east")).contains(tile(worldKey, "east", 1));
        assertThat(worlds.findByKey(worldKey)).contains(new SharedWorld(worldKey));
        assertThat(players.findById(playerId)).contains(new PlayerState(playerId, worldKey, "Player", "start", 0));
        assertThat(definitions.findWorld("missing")).isEmpty();
        assertThat(definitions.findRoom(worldKey, "missing")).isEmpty();
        assertThat(definitions.findTile(worldKey, "missing")).isEmpty();
        assertThat(worlds.findByKey("missing")).isEmpty();
        assertThat(players.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("E11-01/E11-05: explicit reinitialization never resets saved runtime state")
    void initializationIsIdempotent() {
        PlayerState saved = savePosition("east", 0);
        transaction.executeWithoutResult(status -> {
            worlds.createIfAbsent(worldKey);
            players.createIfAbsent(playerId, worldKey, "Replacement name", "start");
        });
        assertThat(players.findById(playerId)).contains(saved);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM shared_world WHERE world_key = ?", Integer.class, worldKey)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM player_state WHERE player_id = ?", Integer.class, playerId)).isEqualTo(1);
    }

    @Test
    @DisplayName("E11-01/E12-02: repeated definition upserts update content without resetting player state")
    void definitionUpdatesPreservePlayerState() {
        PlayerState saved = savePosition("east", 0);
        transaction.executeWithoutResult(status -> {
            definitions.upsertWorld(new WorldDefinition(worldKey, "Updated world", "Updated text", "east"));
            definitions.upsertRoom(new RoomDefinition(worldKey, "hall", "Updated hall", "Updated room"));
            definitions.upsertTile(new TileDefinition(worldKey, "east", "hall", 1, 0, 0, "New tile text", false));
        });
        assertThat(definitions.findWorld(worldKey).orElseThrow().startTileKey()).isEqualTo("east");
        assertThat(definitions.findRoom(worldKey, "hall").orElseThrow().name()).isEqualTo("Updated hall");
        assertThat(definitions.findTile(worldKey, "east").orElseThrow().description()).isEqualTo("New tile text");
        assertThat(definitions.findTile(worldKey, "east").orElseThrow().walkable()).isFalse();
        assertThat(players.findById(playerId)).contains(saved);
    }

    @Test
    @DisplayName("E11-04: propagated application failure rolls back every player write")
    void rollsBackMultipleWrites() {
        UUID secondId = UUID.randomUUID();
        transaction.executeWithoutResult(status -> players.createIfAbsent(secondId, worldKey, "Second", "start"));
        assertThatThrownBy(() -> worldTransactions.inWorld(worldKey, world -> {
            players.savePosition(playerId, worldKey, "east", 0);
            players.savePosition(secondId, worldKey, "east", 0);
            throw new IllegalStateException("Reject entire unit");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(players.findById(playerId).orElseThrow().version()).isZero();
        assertThat(players.findById(secondId).orElseThrow().version()).isZero();
        assertThat(players.findById(playerId).orElseThrow().currentTileKey()).isEqualTo("start");
        assertThat(players.findById(secondId).orElseThrow().currentTileKey()).isEqualTo("start");
    }

    @Test
    @DisplayName("E11-04: a constraint failure rolls back earlier successful writes")
    void databaseFailureRollsBackEarlierWrite() {
        assertThatThrownBy(() -> worldTransactions.inWorld(worldKey, world -> {
            players.savePosition(playerId, worldKey, "east", 0);
            players.createIfAbsent(UUID.randomUUID(), worldKey, "Invalid", "missing");
            return null;
        })).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(players.findById(playerId).orElseThrow().version()).isZero();
        assertThat(players.findById(playerId).orElseThrow().currentTileKey()).isEqualTo("start");
    }

    @Test
    @DisplayName("E10-04/E11-04: stale snapshots cannot overwrite a newer saved position")
    void rejectsStaleVersion() {
        PlayerState saved = savePosition("east", 0);
        assertThatThrownBy(() -> savePosition("start", 0)).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(players.findById(playerId)).contains(saved);
    }

    @Test
    @DisplayName("E11-04: wrong-world, missing-player and invalid-version updates leave state unchanged")
    void rejectsInvalidUpdates() {
        assertThatThrownBy(() -> worldTransactions.inWorld(worldKey,
                world -> players.savePosition(playerId, "other-world", "east", 0)))
                .isInstanceOf(OptimisticLockingFailureException.class);
        assertThatThrownBy(() -> worldTransactions.inWorld(worldKey,
                world -> players.savePosition(UUID.randomUUID(), worldKey, "east", 0)))
                .isInstanceOf(OptimisticLockingFailureException.class);
        assertThatThrownBy(() -> savePosition("east", -1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(players.findById(playerId).orElseThrow().version()).isZero();
    }

    @Test
    @DisplayName("E11-04: all mutation and lock methods require an explicit transaction")
    void requiresTransaction() {
        assertThatThrownBy(() -> definitions.upsertWorld(new WorldDefinition(worldKey, "World", "Text", "start")))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> definitions.upsertRoom(new RoomDefinition(worldKey, "hall", "Hall", "Text")))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> definitions.upsertTile(tile(worldKey, "east", 1)))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> worlds.createIfAbsent(worldKey)).isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> worlds.lockByKey(worldKey)).isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> players.createIfAbsent(playerId, worldKey, "Player", "start"))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> players.savePosition(playerId, worldKey, "east", 0))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    @DisplayName("E11-04: a missing world never invokes the write callback")
    void missingWorldDoesNotInvokeWork() {
        AtomicBoolean invoked = new AtomicBoolean();
        assertThatThrownBy(() -> worldTransactions.inWorld("missing", world -> invoked.getAndSet(true)))
                .isInstanceOf(NoSuchElementException.class);
        assertThat(invoked).isFalse();
        assertThat(worldTransactions.inWorld(worldKey, SharedWorld::worldKey)).isEqualTo(worldKey);
        assertThat(players.findById(playerId).orElseThrow().version()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"blank-name", "whitespace-name", "null-name", "missing-tile", "negative-version", "null-id", "missing-world"})
    @DisplayName("E12-01/E11-04: PostgreSQL rejects invalid runtime records even without Java validation")
    void databaseRejectsInvalidPlayerRecords(String invalid) {
        UUID invalidId = invalid.equals("null-id") ? null : UUID.randomUUID();
        String name = switch (invalid) {
            case "blank-name" -> "   ";
            case "whitespace-name" -> "\t\n\r";
            case "null-name" -> null;
            default -> "Invalid";
        };
        String tileKey = invalid.equals("missing-tile") ? "missing" : "start";
        String selectedWorld = invalid.equals("missing-world") ? "missing" : worldKey;
        int version = invalid.equals("negative-version") ? -1 : 0;
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> jdbc.update("""
                INSERT INTO player_state (player_id, world_key, display_name, current_tile_key, version)
                VALUES (?, ?, ?, ?, ?)
                """, invalidId, selectedWorld, name, tileKey, version)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM player_state WHERE world_key = ?", Integer.class, worldKey)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"duplicate-coordinates", "missing-room", "blank-key", "whitespace-key", "blank-room-name", "blank-world-name"})
    @DisplayName("E12-01/E12-02: PostgreSQL rejects invalid definition keys, names, coordinates and references")
    void databaseRejectsInvalidDefinitions(String invalid) {
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            switch (invalid) {
                case "duplicate-coordinates" -> definitions.upsertTile(tile(worldKey, "duplicate", 0));
                case "missing-room" -> definitions.upsertTile(new TileDefinition(worldKey, "new", "missing", 2, 0, 0, "Text", true));
                case "blank-key" -> definitions.upsertTile(tile(worldKey, " ", 2));
                case "whitespace-key" -> definitions.upsertTile(tile(worldKey, "\t\n", 2));
                case "blank-room-name" -> definitions.upsertRoom(new RoomDefinition(worldKey, "hall", " ", "Text"));
                case "blank-world-name" -> definitions.upsertWorld(new WorldDefinition(worldKey, " ", "Text", "start"));
                default -> throw new AssertionError(invalid);
            }
        })).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(definitions.findWorld(worldKey).orElseThrow().name()).isEqualTo("World");
    }

    @Test
    @DisplayName("E12-01/E11-04: an undefined or foreign-world spawn fails at commit and leaves no partial world")
    void incompleteWorldCannotCommit() {
        String incomplete = "incomplete-" + UUID.randomUUID();
        assertThatThrownBy(() -> transaction.executeWithoutResult(status ->
                definitions.upsertWorld(new WorldDefinition(incomplete, "World", "Text", "start"))))
                .isInstanceOf(RuntimeException.class).hasStackTraceContaining("world_start_tile_fk");
        assertThat(definitions.findWorld(incomplete)).isEmpty();
    }

    @Test
    @DisplayName("E11-01/E12-01: player positions cannot reference tiles from another world")
    void enforcesWorldScopedReferences() {
        String otherWorld = "other-" + UUID.randomUUID();
        createWorld(otherWorld);
        transaction.executeWithoutResult(status -> definitions.upsertTile(tile(otherWorld, "other-only", 2)));
        assertThatThrownBy(() -> savePosition("other-only", 0)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status ->
                players.createIfAbsent(playerId, otherWorld, "Other", "start")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(players.findById(playerId).orElseThrow().worldKey()).isEqualTo(worldKey);
        assertThat(players.findById(playerId).orElseThrow().version()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"world_definition", "room_definition", "tile_definition", "shared_world"})
    @DisplayName("E11-01: referenced definitions/runtime worlds cannot be deleted or strand players")
    void deletionCannotStrandRuntimeState(String table) {
        // Table names come only from this fixed test list; application SQL never interpolates input.
        assertThatThrownBy(() -> transaction.executeWithoutResult(status ->
                jdbc.update("DELETE FROM " + table + " WHERE world_key = ?", worldKey)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(players.findById(playerId).orElseThrow().currentTileKey()).isEqualTo("start");
        assertThat(worlds.findByKey(worldKey)).isPresent();
    }

    @Test
    @DisplayName("E10-04/E11-04: concurrent writers of one player version have exactly one winner")
    void concurrentStaleWritesHaveOneWinner() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> competeForVersion(ready, go, "east"));
            var second = executor.submit(() -> competeForVersion(ready, go, "start"));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            assertThat(first.get(15, TimeUnit.SECONDS) ^ second.get(15, TimeUnit.SECONDS)).isTrue();
            assertThat(players.findById(playerId).orElseThrow().version()).isEqualTo(1);
        } finally {
            go.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("E10-04/E11-04: the world lock serializes authoritative reads before subsequent writes")
    void worldLockSerializesReadValidateWriteUnits() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        CountDownLatch firstHoldingLock = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch secondAttempting = new CountDownLatch(1);
        CountDownLatch secondEntered = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> worldTransactions.inWorld(worldKey, world -> {
                PlayerState current = players.findById(playerId).orElseThrow();
                firstHoldingLock.countDown();
                await(releaseFirst);
                return players.savePosition(playerId, worldKey, "east", current.version());
            }));
            assertThat(firstHoldingLock.await(10, TimeUnit.SECONDS)).isTrue();
            var second = executor.submit(() -> {
                secondAttempting.countDown();
                return worldTransactions.inWorld(worldKey, world -> {
                    secondEntered.countDown();
                    PlayerState current = players.findById(playerId).orElseThrow();
                    assertThat(current.currentTileKey()).isEqualTo("east");
                    return players.savePosition(playerId, worldKey, "start", current.version());
                });
            });
            assertThat(secondAttempting.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(secondEntered.await(200, TimeUnit.MILLISECONDS)).isFalse();
            releaseFirst.countDown();
            assertThat(first.get(15, TimeUnit.SECONDS).version()).isEqualTo(1);
            assertThat(second.get(15, TimeUnit.SECONDS).version()).isEqualTo(2);
            assertThat(players.findById(playerId).orElseThrow().currentTileKey()).isEqualTo("start");
        } finally {
            releaseFirst.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("E11-03/E11-05: real player position/version and definitions survive full application restart")
    void restartPreservesProductionStateAndMigrationHistory() {
        PlayerState saved = savePosition("east", 0);
        context.close();
        context = startApplication();
        bindRepositories();
        assertThat(players.findById(playerId)).contains(saved);
        assertThat(definitions.findTile(worldKey, "east")).contains(tile(worldKey, "east", 1));
        assertThat(worlds.findByKey(worldKey)).contains(new SharedWorld(worldKey));
        assertThat(context.getBean(Flyway.class).info().applied()).hasSize(8);
        assertThat(context.getBean(Flyway.class).info().pending()).isEmpty();
        transaction.executeWithoutResult(status -> players.createIfAbsent(playerId, worldKey, "Reset?", "start"));
        assertThat(players.findById(playerId)).contains(saved);
    }

    private boolean competeForVersion(CountDownLatch ready, CountDownLatch go, String target) {
        ready.countDown();
        await(go);
        try {
            // Exercise the CAS independently of the coarser world lock, using separate connections.
            transaction.executeWithoutResult(status -> players.savePosition(playerId, worldKey, target, 0));
            return true;
        } catch (OptimisticLockingFailureException expected) {
            return false;
        }
    }

    private PlayerState savePosition(String tileKey, long version) {
        return worldTransactions.inWorld(worldKey, world -> players.savePosition(playerId, worldKey, tileKey, version));
    }

    private void createWorld(String key) {
        transaction.executeWithoutResult(status -> {
            definitions.upsertWorld(new WorldDefinition(key, "World", "World text", "start"));
            definitions.upsertRoom(new RoomDefinition(key, "hall", "Hall", "Room text"));
            definitions.upsertTile(tile(key, "start", 0));
            definitions.upsertTile(tile(key, "east", 1));
            worlds.createIfAbsent(key);
        });
    }

    private static TileDefinition tile(String key, String tileKey, int x) {
        return new TileDefinition(key, tileKey, "hall", x, 0, 0, "Tile text", true);
    }

    private void bindRepositories() {
        definitions = context.getBean(WorldDefinitionRepository.class);
        worlds = context.getBean(SharedWorldRepository.class);
        players = context.getBean(PlayerStateRepository.class);
        worldTransactions = context.getBean(WorldTransactions.class);
        transaction = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        jdbc = context.getBean(JdbcTemplate.class);
    }

    private static ConfigurableApplicationContext startApplication() {
        return new SpringApplicationBuilder(TextadventureApplication.class).web(WebApplicationType.NONE).run(
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--spring.main.banner-mode=off", "--logging.level.root=WARN");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("Timed out waiting for concurrent test worker");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }
}
