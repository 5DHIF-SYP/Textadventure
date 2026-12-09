package at.htl.textadventure.application;

import at.htl.textadventure.application.game.GameRuntime;
import at.htl.textadventure.application.session.IssuedPlayerSession;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.domain.Tile;
import at.htl.textadventure.domain.TileConnection;
import at.htl.textadventure.domain.WorldMap;
import at.htl.textadventure.engine.DefaultGameEngine;
import at.htl.textadventure.engine.GameEngine;
import at.htl.textadventure.engine.GameState;
import at.htl.textadventure.engine.WorldState;
import at.htl.textadventure.persistence.*;
import at.htl.textadventure.worlddefinition.GameContent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class GameBoundaryIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired private MockMvc mvc;
    @Autowired private PlayerSessionService sessions;
    @Autowired private PlayerStateRepository players;
    @Autowired private WorldDefinitionRepository definitions;
    @Autowired private SharedWorldRepository worlds;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ConfigurableApplicationContext context;
    private IssuedPlayerSession session;
    private IssuedPlayerSession otherSession;
    private String worldKey;

    @BeforeEach
    void fixture() {
        session = sessions.create("Explorer");
        otherSession = sessions.create("Explorer");
        worldKey = "boundary-" + UUID.randomUUID();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            definitions.upsertWorld(new WorldDefinition(worldKey, "School", "PRIVATE WORLD DESCRIPTION", "start"));
            definitions.upsertRoom(new RoomDefinition(worldKey, "hall", "Hall", "PRIVATE ROOM DESCRIPTION"));
            definitions.upsertTile(new TileDefinition(worldKey, "start", "hall", 0, 0, 0, "Current tile.", true));
            definitions.upsertTile(new TileDefinition(worldKey, "east", "hall", 1, 0, 0, "East tile.", true));
            definitions.upsertTile(new TileDefinition(worldKey, "secret", "hall", 99, 0, 0, "PRIVATE HIDDEN TILE", true));
            worlds.createIfAbsent(worldKey);
            players.createIfAbsent(session.player().id(), worldKey, "Explorer", "start");
            players.createIfAbsent(otherSession.player().id(), worldKey, "Explorer", "secret");
        });
        context.getBean(at.htl.textadventure.time.GameClockService.class).initialize(worldKey);
    }

    @AfterEach
    void removeTestAdapter() {
        // Register/destroy only in this test context. Production has no GameRuntime bean.
        ((DefaultListableBeanFactory) context.getBeanFactory()).destroySingleton("testGameRuntime");
    }

    @Test
    @DisplayName("NFR-05/E12-04: absent adapter returns 501; read-only view shows only own saved location")
    void defaultRuntimeRemainsHonestAndViewIsFiltered() throws Exception {
        command("{\"text\":\"go east\"}").andExpect(status().isNotImplemented())
                .andExpect(jsonPath("$.code").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value("Commands cannot be executed yet. The game engine is not connected."));
        mvc.perform(get("/api/game/view").header("Authorization", bearer(session))
                        .param("playerId", otherSession.player().id().toString()))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"location":{"name":"Hall","description":"Current tile."}}
                        """))
                .andExpect(jsonPath("$", org.hamcrest.Matchers.aMapWithSize(2)))
                .andExpect(jsonPath("$.gameTime.day").value(1))
                .andExpect(jsonPath("$.gameTime.date").isString())
                .andExpect(jsonPath("$.gameTime.time").isString());
        assertUnchanged();
    }

    @Test
    @DisplayName("E02-05/E10-03: real engine move commits before HTTP success and returns destination description")
    void executesRealEngineAndSavesOnlyActingPlayer() throws Exception {
        TestRuntime runtime = installRuntime();
        command("{\"text\":\"  Go east!  \",\"playerId\":\"" + otherSession.player().id() + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.message").value("You walk east.\nYou see nothing special here."))
                .andExpect(jsonPath("$.view.location.description").value("East tile."))
                .andExpect(jsonPath("$.view.directions.west").value("Current tile."))
                .andExpect(jsonPath("$.view.gameTime.date").isString())
                .andExpect(content().string(not(containsString("PRIVATE"))))
                .andExpect(content().string(not(containsString("playerId"))));
        assertThat(players.findById(session.player().id()).orElseThrow().currentTileKey()).isEqualTo("east");
        assertThat(players.findById(session.player().id()).orElseThrow().version()).isEqualTo(1);
        assertThat(players.findById(otherSession.player().id()).orElseThrow().currentTileKey()).isEqualTo("secret");
        assertThat(runtime.saveCalls).isEqualTo(1);
    }

    @Test
    @DisplayName("NFR-05: engine projection exposes descriptions, never raw state or hidden world definitions")
    void fullViewUsesReadOnlyTransactionAndAllowlist() throws Exception {
        TestRuntime runtime = installRuntime();
        mvc.perform(get("/api/game/view").header("Authorization", bearer(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.location.name").value("Hall"))
                .andExpect(jsonPath("$.directions.east").value("East tile."))
                .andExpect(jsonPath("$.directions.north").value("There is no visible passage that way."))
                .andExpect(jsonPath("$.player").doesNotExist())
                .andExpect(jsonPath("$.world").doesNotExist())
                .andExpect(jsonPath("$.location.key").doesNotExist())
                .andExpect(content().string(not(containsString("PRIVATE"))));
        assertThat(runtime.lastLoadReadOnly).isTrue();
        assertThat(runtime.saveCalls).isZero();
        assertUnchanged();
    }

    @Test
    @DisplayName("E02-05/NFR-05: look and rejected commands do not save or increment player version")
    void readonlyAndRejectedCommandsNeverSave() throws Exception {
        TestRuntime runtime = installRuntime();
        command("{\"text\":\"look\"}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
        command("{\"text\":\"go north\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("rejected"))
                .andExpect(jsonPath("$.code").value("MOVE_BLOCKED"))
                .andExpect(jsonPath("$.view").doesNotExist());
        command("{\"text\":\"fly to the moon\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("UNKNOWN_COMMAND"))
                .andExpect(jsonPath("$.message").value(containsString("Type \"help\" for all commands")));
        command("{\"text\":\"tkae chalk\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("UNKNOWN_COMMAND"))
                .andExpect(jsonPath("$.message").value("I do not understand that. Did you mean \"take chalk\"?"));
        command("{\"text\":\"give chalk\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("UNKNOWN_COMMAND"))
                .andExpect(jsonPath("$.message").value("I do not understand that. Try: give <item> to <person>"));
        assertThat(runtime.saveCalls).isZero();
        assertUnchanged();
    }

    @Test
    @DisplayName("E05-02/E05-04/E13-06: inventory is projected through the real runtime without saving")
    void inventoryReplyUsesRuntimeAndDoesNotSave() throws Exception {
        TestRuntime runtime = installRuntime();
        mvc.perform(post("/api/game/commands").header("Authorization", bearer(session))
                        .contentType("application/json").content("{\"text\":\"show inventory\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.inventory.items").isEmpty())
                .andExpect(jsonPath("$.inventory.weightKg").value(0))
                .andExpect(jsonPath("$.inventory.capacityKg").isNumber());
        assertThat(runtime.saveCalls).isZero();
        assertUnchanged();
        command("{\"text\":\"look\"}").andExpect(jsonPath("$.inventory").doesNotExist());
    }

    @Test
    @DisplayName("NFR-06: API/parser share original 1000-code-unit boundary without truncation")
    void parsesLongValidTextAndRejectsOverlongText() throws Exception {
        TestRuntime runtime = installRuntime();
        command("{\"text\":\"" + " ".repeat(996) + "look\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
        command("{\"text\":\"look" + " ".repeat(997) + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        assertThat(runtime.saveCalls).isZero();
        assertUnchanged();
    }

    @Test
    @DisplayName("E11-04/E02-05: failure after actual database write rolls back and never returns success")
    void failureAfterSaveRollsBack() throws Exception {
        TestRuntime runtime = installRuntime();
        runtime.failAfterSave = true;
        command("{\"text\":\"go east\"}").andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("PRIVATE FAILURE"))));
        assertThat(runtime.saveCalls).isEqualTo(1);
        assertUnchanged();
    }

    @Test
    @DisplayName("E10-03/E11-04: stale persistence result becomes conflict without confirming a move")
    void persistenceConflictIsSafe() throws Exception {
        installRuntime().failWithConflict = true;
        command("{\"text\":\"go east\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        assertUnchanged();
    }

    @Test
    @DisplayName("NFR-05/E11-04: a wrong-player engine view is rejected before any save or exposure")
    void inconsistentEngineViewFailsClosed() throws Exception {
        TestRuntime runtime = installRuntime();
        GameEngine delegate = runtime.engine;
        runtime.engine = new GameEngine() {
            @Override
            public at.htl.textadventure.engine.InventoryView inventory(GameState state) {
                return delegate.inventory(state);
            }

            @Override
            public at.htl.textadventure.engine.EngineResult execute(at.htl.textadventure.engine.EngineRequest request) {
                return delegate.execute(request);
            }

            @Override
            public java.util.Optional<at.htl.textadventure.domain.TileLookResult> view(GameState state) {
                return delegate.view(state.withPlayer(state.player().withTileKey("secret")));
            }
        };
        command("{\"text\":\"go east\"}").andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("WORLD_UNAVAILABLE"))
                .andExpect(content().string(not(containsString("PRIVATE HIDDEN TILE"))));
        assertThat(runtime.saveCalls).isZero();
        assertUnchanged();
    }

    @Test
    @DisplayName("NFR-05: inconsistent loaded snapshots fail without exposing a different location")
    void inconsistentLoadedStateFailsClosed() throws Exception {
        TestRuntime runtime = installRuntime();
        runtime.wrongSnapshot = true;
        command("{\"text\":\"go east\"}").andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/game/view").header("Authorization", bearer(session)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(not(containsString("PRIVATE HIDDEN TILE"))));
        assertThat(runtime.saveCalls).isZero();
        assertUnchanged();
    }

    @Test
    @DisplayName("NFR-05: a new session has no automatic gameplay spawn and cannot request another player's view")
    void uninitializedIdentityIsNotSpawned() throws Exception {
        var newcomer = sessions.create("Newcomer");
        installRuntime();
        mvc.perform(get("/api/game/view").header("Authorization", bearer(newcomer))
                        .param("playerId", session.player().id().toString()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PLAYER_NOT_READY"));
        mvc.perform(post("/api/commands").header("Authorization", bearer(newcomer))
                        .contentType("application/json").content("{\"text\":\"look\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PLAYER_NOT_READY"));
        assertThat(players.findById(newcomer.player().id())).isEmpty();
    }

    @Test
    @DisplayName("NFR-05: command and view deny missing/revoked tokens before accessing another player")
    void authenticationProtectsBothEndpoints() throws Exception {
        mvc.perform(get("/api/game/view").param("playerId", session.player().id().toString()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/commands").contentType("application/json").content("{\"text\":\"look\"}"))
                .andExpect(status().isUnauthorized());
        sessions.revoke(session.token());
        mvc.perform(get("/api/game/view").header("Authorization", bearer(session)))
                .andExpect(status().isUnauthorized());
        assertUnchanged();
    }

    private ResultActions command(String json) throws Exception {
        return mvc.perform(post("/api/commands").header("Authorization", bearer(session))
                .contentType("application/json").content(json)).andExpect(header().string("Cache-Control", "no-store"));
    }

    private static String bearer(IssuedPlayerSession issued) {
        return "Bearer " + issued.token();
    }

    private void assertUnchanged() {
        var saved = players.findById(session.player().id()).orElseThrow();
        assertThat(saved.currentTileKey()).isEqualTo("start");
        assertThat(saved.version()).isZero();
    }

    private TestRuntime installRuntime() {
        var runtime = new TestRuntime();
        context.getBeanFactory().registerSingleton("testGameRuntime", runtime);
        return runtime;
    }

    /**
     * Test-only adapter for an intentionally item/NPC-free fixture. It uses the
     * real engine, repositories, transactions and PostgreSQL; it is never packaged
     * or offered as a production replacement for missing state persistence.
     */
    private class TestRuntime implements GameRuntime {
        private GameEngine engine = new DefaultGameEngine(GameContent.builder(new WorldMap(List.of(
                new Tile("start", "Current tile.", true, false),
                new Tile("east", "East tile.", true, false),
                new Tile("secret", "PRIVATE HIDDEN TILE", true, false)), List.of(
                new TileConnection("start", Direction.EAST, "east"),
                new TileConnection("east", Direction.WEST, "start"))), "start").build());
        private boolean failAfterSave;
        private boolean failWithConflict;
        private boolean wrongSnapshot;
        private boolean lastLoadReadOnly;
        private int saveCalls;

        @Override
        public GameEngine engineFor(String requestedWorld) {
            assertThat(requestedWorld).isEqualTo(worldKey);
            return engine;
        }

        @Override
        public GameState load(at.htl.textadventure.persistence.PlayerState player) {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            lastLoadReadOnly = TransactionSynchronizationManager.isCurrentTransactionReadOnly();
            var occupied = Set.copyOf(jdbc.queryForList("""
                    SELECT current_tile_key FROM player_state WHERE world_key = ? AND player_id <> ?
                    """, String.class, player.worldKey(), player.playerId()));
            return new GameState(at.htl.textadventure.engine.PlayerState.startingAt(wrongSnapshot ? "secret" : player.currentTileKey()),
                    new WorldState(Map.of(), Map.of(), occupied));
        }

        @Override
        public void save(at.htl.textadventure.persistence.PlayerState previous, GameState before, GameState after) {
            saveCalls++;
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isFalse();
            assertThat(after.player().inventory()).isEqualTo(before.player().inventory());
            assertThat(after.player().dialogNodes()).isEqualTo(before.player().dialogNodes());
            assertThat(after.world()).isEqualTo(before.world());
            if (failWithConflict) {
                throw new OptimisticLockingFailureException("PRIVATE FAILURE");
            }
            players.savePosition(previous.playerId(), previous.worldKey(), after.player().tileKey(), previous.version());
            if (failAfterSave) {
                throw new IllegalStateException("PRIVATE FAILURE after save");
            }
        }
    }
}
